package ua.kpi.expenses.client;

/**
 * Result of the gRPC GetUser call for an existing user.
 *
 * @param id   user id
 * @param name user name
 * @param role user role
 */
public record RemoteUser(Long id, String name, String role) {
}
