package ua.kpi.expenses.security;

import java.util.List;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Stateless JWT security: public endpoints, role-based URL rules and JSON 401/403 responses.
 */
@Configuration
public class SecurityConfig {

    /**
     * Password hashing with Argon2id (Spring Security defaults, backed by Bouncy Castle).
     *
     * @return password encoder
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    /**
     * Converts the "roles" claim into Spring authorities ("admin" becomes ROLE_ADMIN).
     * Deliberately not a bean: a Converter bean would be picked up by Spring MVC's conversion service.
     *
     * @return JWT to authentication converter
     */
    private static Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter() {
        return jwt -> {
            List<String> roles = jwt.getClaimAsStringList("roles");
            List<GrantedAuthority> authorities = (roles == null ? List.<String>of() : roles).stream()
                    .map(role -> (GrantedAuthority) new SimpleGrantedAuthority(
                            "ROLE_" + role.toUpperCase(Locale.ROOT)))
                    .toList();
            return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
        };
    }

    /**
     * Security filter chain with the access matrix.
     *
     * @param http          HTTP security builder
     * @param entryPoint    401 handler
     * @param deniedHandler 403 handler
     * @return filter chain
     * @throws Exception if the configuration fails
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, ApiAuthenticationEntryPoint entryPoint,
                                           ApiAccessDeniedHandler deniedHandler)
            throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/register", "/login").permitAll()
                        .requestMatchers("/healthz/**", "/error").permitAll()
                        .requestMatchers(HttpMethod.GET, "/users").hasAnyRole("AUDITOR", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/user/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/user/*/role").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/category/global").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/category", "/record").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/category/*", "/record/*")
                        .hasAnyRole("USER", "ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler))
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler));
        return http.build();
    }
}
