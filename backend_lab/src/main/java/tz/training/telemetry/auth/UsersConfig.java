package tz.training.telemetry.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

/**
 * =====================================================================================
 *  TRAINING-ONLY SEED USERS. These well-known passwords are printed in the README.
 *  NEVER ship this class. In production users live in a directory (Keycloak, Entra ID,
 *  government SSO...) and this service only VERIFIES tokens it did not issue.
 * =====================================================================================
 * Passwords are stored as BCrypt hashes (cost 10) in the in-memory store, never as plain text.
 */
@Configuration
public class UsersConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService users(PasswordEncoder enc) {
        return new InMemoryUserDetailsManager(
                User.withUsername("viewer").password(enc.encode("viewer123")).roles("VIEWER").build(),
                User.withUsername("operator").password(enc.encode("operator123")).roles("OPERATOR").build(),
                User.withUsername("admin").password(enc.encode("admin123")).roles("ADMIN").build(),
                // Machine account for a field gateway posting /api/readings.
                // TODO(trainee): Exercise 8 - replace with a per-gateway API key or mTLS client certificate.
                User.withUsername("gateway").password(enc.encode("gateway123")).roles("GATEWAY").build());
    }

    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService users, PasswordEncoder enc) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(enc);
        return new ProviderManager(provider);
    }
}
