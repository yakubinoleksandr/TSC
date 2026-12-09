package ua.kpi.expenses.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT settings ({@code app.security.jwt.*}).
 *
 * @param secret     HMAC secret, at least 32 bytes
 * @param ttlMinutes lifetime of an access token in minutes
 */
@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtProperties(String secret, long ttlMinutes) {
}
