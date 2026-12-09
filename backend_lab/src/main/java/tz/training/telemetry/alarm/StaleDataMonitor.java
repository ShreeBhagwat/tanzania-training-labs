package tz.training.telemetry.alarm;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tz.training.telemetry.config.TelemetryProperties;
import tz.training.telemetry.domain.Alarm;
import tz.training.telemetry.domain.AlarmPriority;
import tz.training.telemetry.domain.Device;
import tz.training.telemetry.repo.DeviceRepository;

/**
 * Raises a STALE_DATA alarm when a device has been silent for {@code telemetry.stale-after-seconds}
 * (default 60 s) and clears it as soon as data resumes.
 *
 * <p>This alarm is raised by the BACKEND itself: if the radio link, gateway or PLC dies, the PLC
 * cannot tell you - silence is the symptom. A dashboard that keeps showing the last value is lying.
 */
@Component
public class StaleDataMonitor {

    private final DeviceRepository devices;
    private final AlarmService alarms;
    private final TelemetryProperties props;
    private final Clock clock;
    /** Devices that never sent anything are measured from application start. */
    private final Instant startedAt;

    public StaleDataMonitor(DeviceRepository devices, AlarmService alarms, TelemetryProperties props, Clock clock) {
        this.devices = devices;
        this.alarms = alarms;
        this.props = props;
        this.clock = clock;
        this.startedAt = clock.instant();
    }

    @Scheduled(fixedDelayString = "${telemetry.stale-check-ms}")
    @Transactional
    public void check() {
        Instant now = clock.instant();
        for (Device d : devices.findAll()) {
            Instant last = d.getLastSeenAt() != null ? d.getLastSeenAt() : startedAt;
            long silentFor = Duration.between(last, now).getSeconds();
            if (silentFor >= props.staleAfterSeconds()) {
                alarms.raise(alarms.findOpenForDevice(d.getId(), Alarm.STALE_DATA),
                        () -> new Alarm(null, d.getId(), Alarm.STALE_DATA,
                                "No data from " + d.getCode() + " for " + silentFor + " s",
                                AlarmPriority.HIGH, now), now);
            } else {
                clearIfActive(d.getId(), now);
            }
        }
    }

    /** Called by ingest: mark the device alive and clear STALE_DATA immediately. */
    @Transactional
    public void onDataReceived(Long deviceId, Instant now) {
        devices.findById(deviceId).ifPresent(d -> {
            d.setLastSeenAt(now);
            devices.save(d);
        });
        clearIfActive(deviceId, now);
    }

    private void clearIfActive(Long deviceId, Instant now) {
        alarms.findOpenForDevice(deviceId, Alarm.STALE_DATA)
                .filter(a -> a.getState().isActive())
                .ifPresent(a -> alarms.clearCondition(a, now));
    }
}
