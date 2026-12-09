package ua.kpi.expenses.user;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of POST /user.
 *
 * @param name user name
 */
public record CreateUserRequest(@NotBlank(message = "name must not be blank") String name) {
}
