package tz.training.telemetry.alarm;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tz.training.telemetry.IntegrationTestBase;
import tz.training.telemetry.domain.Alarm;
import tz.training.telemetry.domain.AlarmState;
import tz.training.telemetry.domain.Device;
import tz.training.telemetry.domain.Quality;
import tz.training.telemetry.domain.Tag;
import tz.training.telemetry.ingest.ReadingBatchRequest;
import tz.training.telemetry.ingest.ReadingIngestService;
import tz.training.telemetry.repo.DeviceRepository;
import tz.training.telemetry.repo.TagRepository;

import static org.assertj.core.api.Assertions.assertThat;

class StaleDataMonitorTest extends IntegrationTestBase {

    @Autowired StaleDataMonitor monitor;
    @Autowired AlarmService alarmService;
    @Autowired DeviceRepository devices;
    @Autowired TagRepository tags;
    @Autowired ReadingIngestService ingest;

    @Test
    void staleDataRaisedAfter60sOfSilence_andClearedWhenDataResumes() {
        Device created = new Device("TEST-" + UUID.randomUUID().toString().substring(0, 8), "Test borehole");
        created.setLastSeenAt(clock.instant());
        Device d = devices.save(created);
        Tag level = tags.save(new Tag(d.getId(), d.getCode() + "_LEVEL", "%", 0, 100, 0, 100, 0));

        clock.advanceSeconds(59);
        monitor.check();
        assertThat(alarmService.findOpenForDevice(d.getId(), Alarm.STALE_DATA)).as("59 s is not stale yet").isEmpty();

        clock.advanceSeconds(1);
        monitor.check();
        Alarm stale = alarmService.findOpenForDevice(d.getId(), Alarm.STALE_DATA).orElseThrow();
        assertThat(stale.getState()).isEqualTo(AlarmState.ACTIVE_UNACKED);
        assertThat(stale.getTagId()).isNull();

        monitor.check(); // running again must not create a duplicate
        assertThat(alarmService.list(true).stream()
                .filter(a -> d.getId().equals(a.getDeviceId()) && Alarm.STALE_DATA.equals(a.getCode())))
                .hasSize(1);

        // Data resumes -> cleared immediately (still needs an ack because nobody acked it).
        Instant now = clock.instant();
        ingest.ingest(List.of(new ReadingBatchRequest.Item(level.getId(), now, 42.0, Quality.GOOD)));
        Alarm after = alarmService.findOpenForDevice(d.getId(), Alarm.STALE_DATA).orElseThrow();
        assertThat(after.getState()).isEqualTo(AlarmState.CLEARED_UNACKED);

        assertThat(alarmService.ack(after.getId(), "operator", now).getState()).isEqualTo(AlarmState.CLEARED);
        assertThat(alarmService.findOpenForDevice(d.getId(), Alarm.STALE_DATA)).isEmpty();
    }
}
