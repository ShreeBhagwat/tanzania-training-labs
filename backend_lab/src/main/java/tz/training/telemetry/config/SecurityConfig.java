package tz.training.telemetry.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tz.training.telemetry.auth.JwtProperties;
import tz.training.telemetry.web.GlobalExceptionHandler;

/**
 * Stateless JWT security.
 * <ul>
 *   <li>401 = "who are you?"  (no token / bad token / expired)  -> code AUTH_REQUIRED or INVALID_TOKEN</li>
 *   <li>403 = "I know you, but you may not do this" (e.g. VIEWER acks an alarm) -> code FORBIDDEN_ROLE</li>
 * </ul>
 * CSRF is disabled because we never use cookies: the token travels in the Authorization header.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain api(HttpSecurity http, ObjectMapper mapper) throws Exception {
        AuthenticationEntryPoint unauthorized = (req, res, ex) -> {
            boolean hadToken = req.getHeader("Authorization") != null;
            res.setHeader("WWW-Authenticate", "Bearer");
            write(res, mapper, GlobalExceptionHandler.problem(HttpStatus.UNAUTHORIZED,
                    hadToken ? "INVALID_TOKEN" : "AUTH_REQUIRED",
                    hadToken ? "Bearer token is invalid or expired - log in again"
                             : "Missing bearer token - call POST /api/auth/login first"));
        };
        AccessDeniedHandler forbidden = (req, res, ex) -> write(res, mapper,
                GlobalExceptionHandler.problem(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                        "Your role is not allowed to do this"));

        http
            .csrf(c -> c.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/error", "/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/readings").hasAnyRole("GATEWAY", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/alarms/*/ack").hasAnyRole("OPERATOR", "ADMIN")
                .requestMatchers("/api/sim/**").hasRole("ADMIN")
                .requestMatchers("/api/**").authenticated()
                .anyRequest().denyAll())
            .oauth2ResourceServer(o -> o
                .authenticationEntryPoint(unauthorized)
                .accessDeniedHandler(forbidden)
                .jwt(j -> j.jwtAuthenticationConverter(rolesConverter())))
            .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden));
        return http.build();
    }

    private static void write(HttpServletResponse res, ObjectMapper mapper, ProblemDetail pd) throws IOException {
        res.setStatus(pd.getStatus());
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(res.getOutputStream(), pd);
    }

    /** Map the "roles" claim ["OPERATOR"] to Spring authorities ["ROLE_OPERATOR"]. */
    private static JwtAuthenticationConverter rolesConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter c = new JwtAuthenticationConverter();
        c.setJwtGrantedAuthoritiesConverter(roles);
        return c;
    }

    private static SecretKey key(JwtProperties props) {
        byte[] bytes = props.secret().getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 bytes for HS256");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(JwtProperties props) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key(props)));
    }

    @Bean
    public JwtDecoder jwtDecoder(JwtProperties props) {
        // Verifies signature (HS256 only - "alg":"none" or RS/HS confusion is rejected) and exp/nbf.
        return NimbusJwtDecoder.withSecretKey(key(props)).macAlgorithm(MacAlgorithm.HS256).build();
    }

    /**
     * CORS: open for localhost dev (Flutter web runs on http://localhost:<random port>).
     * Mobile/desktop Flutter apps do not need CORS at all - only browsers enforce it.
     * TODO(trainee): Exercise 10 - before going live, replace the patterns with the exact production
     *  origin(s), e.g. https://ops.water-utility.example, and never use "*" together with credentials.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOriginPatterns(List.of("http://localhost:[*]", "http://127.0.0.1:[*]"));
        cfg.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource src = new UrlBasedCorsConfigurationSource();
        src.registerCorsConfiguration("/api/**", cfg);
        return src;
    }
}
