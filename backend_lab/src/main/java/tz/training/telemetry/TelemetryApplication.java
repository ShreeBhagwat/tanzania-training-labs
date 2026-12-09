package tz.training.telemetry;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the telemetry backend teaching lab.
 *
 * <p>Scenario: a public water utility. A field gateway (or the built-in {@code DataSimulator})
 * pushes PLC readings for "Reservoir R1 / Pump station P1"; operators watch values and
 * acknowledge alarms from a Flutter app; managers look at Grafana.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class TelemetryApplication {
    public static void main(String[] args) {
        SpringApplication.run(TelemetryApplication.class, args);
    }
}
