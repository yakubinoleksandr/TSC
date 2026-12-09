package ua.kpi.expenses.security;

import java.util.List;
import org.springframework.security.oauth2.jwt.Jwt;
import ua.kpi.expenses.user.Role;

/**
 * The authenticated caller, extracted from the validated access token.
 *
 * @param id   id of the user (JWT subject)
 * @param role role of the user (JWT "roles" claim)
 */
public record CurrentUser(Long id, Role role) {

    /**
     * Builds the caller from a validated JWT.
     *
     * @param jwt validated access token
     * @return current user
     */
    public static CurrentUser from(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        Role role = roles == null || roles.isEmpty() ? Role.USER : Role.fromValue(roles.get(0));
        return new CurrentUser(Long.valueOf(jwt.getSubject()), role);
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isUser() {
        return role == Role.USER;
    }
}
