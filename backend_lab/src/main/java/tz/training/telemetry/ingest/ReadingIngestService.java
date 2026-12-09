package tz.training.telemetry.ingest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.training.telemetry.alarm.AlarmEngine;
import tz.training.telemetry.alarm.StaleDataMonitor;
import tz.training.telemetry.config.TelemetryProperties;
import tz.training.telemetry.domain.Quality;
import tz.training.telemetry.domain.Reading;
import tz.training.telemetry.domain.Tag;
import tz.training.telemetry.repo.ReadingRepository;
import tz.training.telemetry.repo.TagRepository;
import tz.training.telemetry.web.ApiException;

/**
 * The ingest pipeline. For every batch:
 * <ol>
 *   <li>validate the whole batch first (unknown tag, timestamp too far in the future) - all or nothing</li>
 *   <li>scale raw -> engineering units</li>
 *   <li>feed PLC alarm coils to the {@link AlarmEngine} (EVERY sample, before the deadband)</li>
 *   <li>apply the deadband (+ heartbeat) and store only interesting values</li>
 *   <li>mark the device as "seen" so STALE_DATA clears</li>
 * </ol>
 */
@Service
public class ReadingIngestService {

    private static final Logger log = LoggerFactory.getLogger(ReadingIngestService.class);

    private final TagRepository tags;
    private final ReadingRepository readings;
    private final AlarmEngine alarmEngine;
    private final StaleDataMonitor staleMonitor;
    private final TelemetryProperties props;
    private final Clock clock;

    /** Last STORED value per tag (cache so the deadband does not hit the DB for every sample). */
    private final Map<Long, Reading> lastStored = new ConcurrentHashMap<>();

    public ReadingIngestService(TagRepository tags, ReadingRepository readings, AlarmEngine alarmEngine,
                                StaleDataMonitor staleMonitor, TelemetryProperties props, Clock clock) {
        this.tags = tags;
        this.readings = readings;
        this.alarmEngine = alarmEngine;
        this.staleMonitor = staleMonitor;
        this.props = props;
        this.clock = clock;
    }

    @Transactional
    public synchronized IngestResult ingest(List<ReadingBatchRequest.Item> items) {
        Instant now = clock.instant();
        Map<Long, Tag> tagById = tags.findAllById(items.stream().map(ReadingBatchRequest.Item::tagId).toList())
                .stream().collect(Collectors.toMap(Tag::getId, Function.identity()));

        // 1. Validate the whole batch before touching anything (atomic: a gateway can simply retry).
        List<ApiException.FieldError> errors = new ArrayList<>();
        Instant latestAllowed = now.plusSeconds(props.maxFutureSkewSeconds());
        for (int i = 0; i < items.size(); i++) {
            ReadingBatchRequest.Item it = items.get(i);
            if (!tagById.containsKey(it.tagId())) {
                errors.add(new ApiException.FieldError("readings[" + i + "].tagId", "unknown tag " + it.tagId()));
            }
            if (it.ts().isAfter(latestAllowed)) {
                errors.add(new ApiException.FieldError("readings[" + i + "].ts",
                        "is more than " + props.maxFutureSkewSeconds() + " s in the future (check gateway clock/NTP)"));
            }
            if (!Double.isFinite(it.value())) { // defence in depth; @FiniteNumber normally catches this
                errors.add(new ApiException.FieldError("readings[" + i + "].value", "must be a finite number"));
            }
        }
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_READINGS",
                    errors.size() + " problem(s) in batch; nothing was stored", errors);
        }

        int stored = 0;
        int skipped = 0;
        Set<Long> devicesSeen = new HashSet<>();
        for (ReadingBatchRequest.Item it : items) {
            Tag tag = tagById.get(it.tagId());
            double eng = Scaling.toEngineering(tag, it.value());
            Quality q = it.qualityOrGood();
            devicesSeen.add(tag.getDeviceId());

            // 2. Alarm coils see every sample - an on-delay timer must not be fooled by the deadband.
            if (tag.getPlcAlarmCoil() != null && q != Quality.BAD) {
                alarmEngine.onCoilSample(tag, eng >= 0.5);
            }

            // 3. Deadband + heartbeat.
            if (shouldStore(tag, eng, q, it.ts())) {
                Reading saved = readings.save(new Reading(tag.getId(), it.ts(), eng, q));
                lastStored.put(tag.getId(), saved);
                stored++;
            } else {
                skipped++;
            }
        }

        // 4. Device liveness -> STALE_DATA handling.
        devicesSeen.forEach(deviceId -> staleMonitor.onDataReceived(deviceId, now));

        // 5. Let the engine react immediately (it is also re-evaluated every second by a scheduler).
        alarmEngine.evaluate();

        log.debug("ingest received={} stored={} skipped={}", items.size(), stored, skipped);
        return new IngestResult(items.size(), stored, skipped);
    }

    private boolean shouldStore(Tag tag, double eng, Quality q, Instant ts) {
        Reading last = lastStored.computeIfAbsent(tag.getId(),
                id -> readings.findFirstByTagIdOrderByTsDesc(id).orElse(null));
        if (last == null) {
            return true;
        }
        if (last.getQuality() != q) {
            return true; // quality changes are always interesting
        }
        if (Duration.between(last.getTs(), ts).getSeconds() >= props.maxSilenceSeconds()) {
            return true; // heartbeat: prove the signal is alive even when the value is flat
        }
        return Scaling.passesDeadband(last.getValue(), eng, tag.getDeadband());
    }

    /** For tests / admin: forget cached last values (e.g. after deleting readings). */
    public void clearCache() {
        lastStored.clear();
    }
}
