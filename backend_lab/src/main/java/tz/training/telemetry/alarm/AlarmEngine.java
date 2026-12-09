package tz.training.telemetry.alarm;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tz.training.telemetry.domain.Alarm;
import tz.training.telemetry.domain.Tag;
import tz.training.telemetry.repo.TagRepository;

/**
 * Turns raw PLC alarm coils (boolean tags with {@code plcAlarmCoil}) into real alarms.
 *
 * <p>Why not just "coil = 1 -> alarm"? Because a level switch bouncing at the threshold would
 * raise and clear 30 alarms a minute (chattering) and operators would start ignoring them.
 * So we use timers:
 * <ul>
 *   <li><b>on-delay</b>: the coil must stay TRUE for {@code onDelaySeconds} before we raise.</li>
 *   <li><b>off-delay</b>: the coil must stay FALSE for {@code offDelaySeconds} before we clear.</li>
 * </ul>
 * Timing uses the SERVER clock (injected, so tests can fast-forward), not the gateway timestamp,
 * because gateway clocks drift and batches arrive late.
 */
@Component
public class AlarmEngine {

    /** Current coil value and since when (server time) it has had this value. */
    record CoilState(boolean on, Instant since) {
    }

    private final Map<Long, CoilState> coils = new ConcurrentHashMap<>();
    private final TagRepository tags;
    private final AlarmService alarms;
    private final Clock clock;

    public AlarmEngine(TagRepository tags, AlarmService alarms, Clock clock) {
        this.tags = tags;
        this.alarms = alarms;
        this.clock = clock;
    }

    /** Called by the ingest pipeline for every coil sample. Only a CHANGE restarts the timer. */
    public void onCoilSample(Tag tag, boolean on) {
        coils.compute(tag.getId(), (id, prev) ->
                (prev == null || prev.on() != on) ? new CoilState(on, clock.instant()) : prev);
    }

    /** Re-evaluate all timers. Runs every second, and right after each ingest batch. */
    @Scheduled(fixedDelayString = "${telemetry.alarm-eval-ms}")
    @Transactional
    public synchronized void evaluate() {
        Instant now = clock.instant();
        for (Tag tag : tags.findByPlcAlarmCoilIsNotNull()) {
            CoilState s = coils.get(tag.getId());
            if (s == null) {
                continue; // no data yet for this coil
            }
            Optional<Alarm> open = alarms.findOpenForTag(tag.getId(), tag.getPlcAlarmCoil());
            boolean alarmActive = open.map(a -> a.getState().isActive()).orElse(false);
            Duration held = Duration.between(s.since(), now);

            if (s.on() && !alarmActive && held.compareTo(Duration.ofSeconds(tag.getOnDelaySeconds())) >= 0) {
                alarms.raise(open, () -> new Alarm(tag.getId(), tag.getDeviceId(), tag.getPlcAlarmCoil(),
                        tag.getAlarmMessage(), tag.getAlarmPriority(), now), now);
            } else if (!s.on() && alarmActive
                    && held.compareTo(Duration.ofSeconds(tag.getOffDelaySeconds())) >= 0) {
                alarms.clearCondition(open.get(), now);
            }
        }
        // TODO(trainee): Exercise 1 - add a MEDIUM priority ANALOG limit rule computed by the backend
        //  (not a PLC coil): e.g. raise "R1_CHLORINE_LOW" (MEDIUM) when R1_CHLORINE < 0.2 mg/L for 30 s,
        //  clear when > 0.3 mg/L (hysteresis!). Hint: keep a CoilState-like timer keyed by rule name and
        //  feed it from ReadingIngestService for the chlorine tag. Add a test like AlarmEngineTest.
    }

    /** Test helper: forget all timers. */
    void reset() {
        coils.clear();
    }
}
