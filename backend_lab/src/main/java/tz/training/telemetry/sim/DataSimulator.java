package tz.training.telemetry.sim;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tz.training.telemetry.domain.Quality;
import tz.training.telemetry.domain.Tag;
import tz.training.telemetry.ingest.ReadingBatchRequest;
import tz.training.telemetry.ingest.ReadingIngestService;
import tz.training.telemetry.ingest.Scaling;
import tz.training.telemetry.repo.TagRepository;

/**
 * Pretends to be the field gateway for "Reservoir R1 / Pump station P1": every 2 s it produces RAW
 * PLC values and pushes them through the SAME ingest pipeline as a real gateway would.
 *
 * <ul>
 *   <li>Level oscillates 48..~93 % with a 2-minute period plus noise.</li>
 *   <li>High-high coil = level &gt; 90 %: it chatters near the threshold (on-delay filters that)
 *       and is TRUE for ~15 s per cycle -> the alarm really appears in the demo.</li>
 *   <li>Pump runs with hysteresis (start below 55 %, stop above 85 %).</li>
 * </ul>
 * Stop it with POST /api/sim/stop (ADMIN) and after 60 s a STALE_DATA alarm appears.
 */
@Component
public class DataSimulator {

    private static final Logger log = LoggerFactory.getLogger(DataSimulator.class);

    private final AtomicBoolean running;
    private final ReadingIngestService ingest;
    private final TagRepository tags;
    private final Clock clock;
    private final Random rnd = new Random(42);
    private boolean pumpOn = false;

    public DataSimulator(@Value("${sim.enabled:false}") boolean enabled, ReadingIngestService ingest,
                         TagRepository tags, Clock clock) {
        this.running = new AtomicBoolean(enabled);
        this.ingest = ingest;
        this.tags = tags;
        this.clock = clock;
    }

    public boolean isRunning() {
        return running.get();
    }

    public void start() {
        running.set(true);
        log.info("simulator started");
    }

    public void stop() {
        running.set(false);
        log.info("simulator stopped - expect STALE_DATA after telemetry.stale-after-seconds");
    }

    @Scheduled(initialDelayString = "${sim.initial-delay-ms:3000}", fixedRateString = "${sim.period-ms:2000}")
    public void tick() {
        if (!running.get()) {
            return;
        }
        try {
            ingest.ingest(generate(clock.instant()));
        } catch (RuntimeException e) {
            log.warn("simulator tick failed: {}", e.getMessage());
        }
    }

    List<ReadingBatchRequest.Item> generate(Instant now) {
        double t = now.toEpochMilli() / 1000.0;
        double level = 70 + 22 * Math.sin(2 * Math.PI * t / 120.0) + rnd.nextGaussian() * 0.8;
        if (level < 55) {
            pumpOn = true;
        } else if (level > 85) {
            pumpOn = false;
        }
        double flow = pumpOn ? 160 + rnd.nextGaussian() * 4 : 0;
        double pressure = pumpOn ? 4.2 + rnd.nextGaussian() * 0.08 : 1.1 + rnd.nextGaussian() * 0.03;
        double chlorine = 0.5 + 0.15 * Math.sin(2 * Math.PI * t / 900.0) + rnd.nextGaussian() * 0.01;
        boolean levelHH = level > 90;

        List<ReadingBatchRequest.Item> out = new ArrayList<>();
        add(out, "R1_LEVEL", level, now);
        add(out, "P1_FLOW", flow, now);
        add(out, "P1_PRESSURE", pressure, now);
        add(out, "R1_CHLORINE", chlorine, now);
        add(out, "P1_RUNNING", pumpOn ? 1 : 0, now);
        add(out, "R1_LEVEL_HH", levelHH ? 1 : 0, now);
        return out;
    }

    private void add(List<ReadingBatchRequest.Item> out, String tagName, double eng, Instant now) {
        tags.findByName(tagName).ifPresent(tag -> out.add(
                new ReadingBatchRequest.Item(tag.getId(), now, rawOf(tag, eng), Quality.GOOD)));
    }

    /** Fake what the PLC would send: integer ADC counts. */
    private static double rawOf(Tag tag, double eng) {
        return Math.round(Scaling.toRaw(tag, eng));
    }
}
