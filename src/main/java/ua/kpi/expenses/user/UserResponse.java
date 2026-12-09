package ua.kpi.expenses.user;

/**
 * User representation returned by the API (never contains the password hash).
 *
 * @param id   unique identifier
 * @param name user name
 * @param role user role
 */
public record UserResponse(Long id, String name, Role role) {

    /**
     * Converts an entity to its API representation.
     *
     * @param user entity
     * @return response DTO
     */
    public static UserResponse from(UserEntity user) {
        return new UserResponse(user.getId(), user.getName(), user.getRole());
    }
}
