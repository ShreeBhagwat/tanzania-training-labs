package tz.training.telemetry.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Scheduled jobs (simulator, alarm delay evaluation, stale-data monitor) are switched on here.
 * Tests set {@code app.scheduling.enabled=false} and call the jobs by hand with a fake clock.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
