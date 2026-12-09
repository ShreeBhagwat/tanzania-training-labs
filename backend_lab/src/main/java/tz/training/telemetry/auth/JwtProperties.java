package tz.training.telemetry.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param secret     HS256 shared secret, at least 32 bytes. Comes from env var JWT_SECRET.
 * @param ttlSeconds token lifetime (default 3600 = 1 h)
 * @param issuer     "iss" claim
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, long ttlSeconds, String issuer) {
}
