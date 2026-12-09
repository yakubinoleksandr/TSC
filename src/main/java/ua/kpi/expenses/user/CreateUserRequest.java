package ua.kpi.expenses.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /user.
 *
 * @param name user name
 */
public record CreateUserRequest(
        @NotBlank(message = "name must not be blank")
        @Size(max = 100, message = "name must be at most 100 characters long")
        String name) {
}
