package ua.kpi.expenses.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of POST /login.
 *
 * @param name     user name (login)
 * @param password password
 */
public record LoginRequest(
        @NotBlank(message = "name must not be blank") String name,
        @NotBlank(message = "password must not be blank") String password) {
}
