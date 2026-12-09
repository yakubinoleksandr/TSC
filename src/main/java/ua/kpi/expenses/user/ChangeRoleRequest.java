package ua.kpi.expenses.user;

import jakarta.validation.constraints.NotNull;

/**
 * Body of PUT /user/{id}/role.
 *
 * @param role new role ("user", "auditor" or "admin")
 */
public record ChangeRoleRequest(@NotNull(message = "role is required") Role role) {
}
