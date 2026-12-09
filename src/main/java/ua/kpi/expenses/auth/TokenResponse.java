package ua.kpi.expenses.auth;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Response of POST /login.
 *
 * @param accessToken signed JWT
 * @param tokenType   always "Bearer"
 * @param expiresIn   lifetime of the token in seconds
 */
public record TokenResponse(
        @JsonProperty("access_token") String accessToken,
        @JsonProperty("token_type") String tokenType,
        @JsonProperty("expires_in") long expiresIn) {
}
