package ua.kpi.expenses.security;

import ua.kpi.expenses.common.ForbiddenException;

/**
 * The authenticated caller, as confirmed by the User Service.
 *
 * @param id    id of the user
 * @param role  role of the user
 * @param token the caller's access token, forwarded to the User Service in gRPC metadata
 */
public record CurrentUser(Long id, Role role, String token) {

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isUser() {
        return role == Role.USER;
    }

    /**
     * Fails with 403 unless the caller has one of the given roles.
     *
     * @param allowed accepted roles
     */
    public void requireAnyRole(Role... allowed) {
        for (Role candidate : allowed) {
            if (candidate == role) {
                return;
            }
        }
        throw new ForbiddenException("Access denied: insufficient privileges");
    }
}
