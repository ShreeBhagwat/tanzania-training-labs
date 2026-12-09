package tz.training.telemetry.sim;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tz.training.telemetry.domain.AlarmPriority;
import tz.training.telemetry.domain.Device;
import tz.training.telemetry.domain.Tag;
import tz.training.telemetry.repo.DeviceRepository;
import tz.training.telemetry.repo.TagRepository;

/**
 * Creates the demo device and its tags if they do not exist yet (idempotent: safe on every start,
 * also against the persistent Postgres database).
 *
 * <p>Raw ranges 0..27648 are what a Siemens S7 analog input module delivers for 4-20 mA.
 */
@Component
@Order(1)
public class DataSeeder implements ApplicationRunner {

    public static final String DEVICE_CODE = "R1-P1";
    public static final double S7_RAW_MAX = 27648;

    private final DeviceRepository devices;
    private final TagRepository tags;

    public DataSeeder(DeviceRepository devices, TagRepository tags) {
        this.devices = devices;
        this.tags = tags;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Device d = devices.findByCode(DEVICE_CODE)
                .orElseGet(() -> devices.save(new Device(DEVICE_CODE, "Reservoir R1 / Pump station P1")));
        Long id = d.getId();
        seed(new Tag(id, "R1_LEVEL", "%", 0, S7_RAW_MAX, 0, 100, 0.5));
        seed(new Tag(id, "P1_FLOW", "m3/h", 0, S7_RAW_MAX, 0, 250, 1.0));
        seed(new Tag(id, "P1_PRESSURE", "bar", 0, S7_RAW_MAX, 0, 10, 0.05));
        seed(new Tag(id, "R1_CHLORINE", "mg/L", 0, S7_RAW_MAX, 0, 2, 0.02));
        seed(new Tag(id, "P1_RUNNING", "bool", 0, 1, 0, 1, 0));
        // PLC alarm coil: on-delay 5 s, off-delay 10 s.
        // TODO(trainee): Exercise 2 - change the off-delay to 30 s (and the on-delay to 0 s), restart and
        //  watch /api/alarms: what happens to chattering? Which values would YOU pick for a real reservoir?
        seed(new Tag(id, "R1_LEVEL_HH", "bool", 0, 1, 0, 1, 0)
                .asAlarmCoil("R1_LEVEL_HH", AlarmPriority.HIGH, "Reservoir R1 level high-high (overflow risk)", 5, 10));
    }

    private void seed(Tag t) {
        if (tags.findByName(t.getName()).isEmpty()) {
            tags.save(t);
        }
    }
}
