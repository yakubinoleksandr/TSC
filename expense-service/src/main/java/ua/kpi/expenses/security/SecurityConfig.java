package ua.kpi.expenses.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import ua.kpi.expenses.client.UserServiceClient;

/**
 * Stateless security: everything except /healthz requires a token that the User Service accepts.
 * Role rules are enforced in the services so that REST and JSON-RPC share them.
 */
@Configuration
public class SecurityConfig {

    /**
     * Security filter chain.
     *
     * @param http         HTTP security builder
     * @param entryPoint   401 handler
     * @param userService  gRPC client used to validate tokens
     * @param objectMapper JSON mapper
     * @return filter chain
     * @throws Exception if the configuration fails
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, ApiAuthenticationEntryPoint entryPoint,
                                           UserServiceClient userService, ObjectMapper objectMapper)
            throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/healthz/**", "/error").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling.authenticationEntryPoint(entryPoint))
                .addFilterBefore(new TokenAuthenticationFilter(userService, objectMapper),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
