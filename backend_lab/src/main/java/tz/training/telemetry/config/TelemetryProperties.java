package tz.training.telemetry.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * All lab tunables in one place (bound from {@code telemetry.*} in application.yml).
 *
 * @param maxFutureSkewSeconds readings with a timestamp further than this in the future are rejected
 * @param maxSilenceSeconds    even if a value stays inside its deadband, store it at least this often
 *                             (a "heartbeat"), so dashboards can tell "flat" from "dead"
 * @param staleAfterSeconds    raise STALE_DATA when a device has sent nothing for this long
 * @param staleCheckMs         how often the stale-data monitor runs
 * @param alarmEvalMs          how often the alarm engine re-evaluates on/off delays
 */
@ConfigurationProperties(prefix = "telemetry")
public record TelemetryProperties(
        long maxFutureSkewSeconds,
        long maxSilenceSeconds,
        long staleAfterSeconds,
        long staleCheckMs,
        long alarmEvalMs) {
}
