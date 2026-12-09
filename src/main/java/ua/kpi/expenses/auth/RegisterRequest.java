package ua.kpi.expenses.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /register.
 *
 * @param name     unique user name, also used as the login
 * @param password password, 8 to 128 characters
 */
public record RegisterRequest(
        @NotBlank(message = "name must not be blank")
        @Size(min = 3, max = 100, message = "name must be between 3 and 100 characters long")
        String name,
        @NotBlank(message = "password must not be blank")
        @Size(min = 8, max = 128, message = "password must be between 8 and 128 characters long")
        String password) {
}
