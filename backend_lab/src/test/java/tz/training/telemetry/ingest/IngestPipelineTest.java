package tz.training.telemetry.ingest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tz.training.telemetry.IntegrationTestBase;
import tz.training.telemetry.domain.Quality;
import tz.training.telemetry.domain.Reading;
import tz.training.telemetry.domain.Tag;
import tz.training.telemetry.repo.DeviceRepository;
import tz.training.telemetry.repo.ReadingRepository;
import tz.training.telemetry.repo.TagRepository;
import tz.training.telemetry.sim.DataSeeder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Scaling + deadband + heartbeat through the real ingest service and database. */
class IngestPipelineTest extends IntegrationTestBase {

    @Autowired ReadingIngestService ingest;
    @Autowired TagRepository tags;
    @Autowired DeviceRepository devices;
    @Autowired ReadingRepository readings;

    @Test
    void scalesRawToEngineeringUnits_andAppliesDeadbandAndHeartbeat() {
        Long deviceId = devices.findByCode(DataSeeder.DEVICE_CODE).orElseThrow().getId();
        Tag t = tags.save(new Tag(deviceId, "TEST_LVL_" + UUID.randomUUID().toString().substring(0, 8),
                "%", 0, 27648, 0, 100, 0.5));
        Instant t0 = clock.instant();

        IngestResult r1 = ingest.ingest(List.of(item(t, t0, 13824)));              // 50.0 %
        assertThat(r1.stored()).isEqualTo(1);

        IngestResult r2 = ingest.ingest(List.of(item(t, t0.plusSeconds(2), 13900))); // 50.27 %: inside deadband
        assertThat(r2.stored()).isZero();
        assertThat(r2.skippedByDeadband()).isEqualTo(1);

        IngestResult r3 = ingest.ingest(List.of(item(t, t0.plusSeconds(4), 14000))); // 50.64 %: outside
        assertThat(r3.stored()).isEqualTo(1);

        // Flat for 30 s -> stored anyway as a heartbeat (max-silence-seconds=30).
        IngestResult r4 = ingest.ingest(List.of(item(t, t0.plusSeconds(34), 14000)));
        assertThat(r4.stored()).isEqualTo(1);

        assertThat(readings.countByTagId(t.getId())).isEqualTo(3);
        Reading first = readings.findByTagIdAndTsGreaterThanEqualAndTsLessThanOrderByTsAsc(
                t.getId(), t0, t0.plusSeconds(1)).get(0);
        assertThat(first.getValue()).isCloseTo(50.0, within(1e-9));
    }

    @Test
    void qualityChangeIsAlwaysStored() {
        Long deviceId = devices.findByCode(DataSeeder.DEVICE_CODE).orElseThrow().getId();
        Tag t = tags.save(new Tag(deviceId, "TEST_Q_" + UUID.randomUUID().toString().substring(0, 8),
                "bar", 0, 10, 0, 10, 1.0));
        Instant t0 = clock.instant();
        ingest.ingest(List.of(item(t, t0, 5)));
        IngestResult r = ingest.ingest(List.of(
                new ReadingBatchRequest.Item(t.getId(), t0.plusSeconds(1), 5.0, Quality.BAD)));
        assertThat(r.stored()).isEqualTo(1);
    }

    private static ReadingBatchRequest.Item item(Tag t, Instant ts, double raw) {
        return new ReadingBatchRequest.Item(t.getId(), ts, raw, Quality.GOOD);
    }
}
