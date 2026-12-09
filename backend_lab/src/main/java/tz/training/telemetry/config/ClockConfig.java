package tz.training.telemetry.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * We never call {@code Instant.now()} directly in business code: we inject a {@link Clock}.
 * Tests replace it with a controllable clock so on-delay / off-delay / stale-data logic can be
 * tested in milliseconds instead of waiting real seconds.
 */
@Configuration
public class ClockConfig {
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
