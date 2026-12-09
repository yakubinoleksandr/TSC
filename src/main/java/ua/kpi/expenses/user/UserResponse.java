package ua.kpi.expenses.user;

/**
 * User representation returned by the API.
 *
 * @param id   unique identifier
 * @param name user name
 */
public record UserResponse(Long id, String name) {

    static UserResponse from(UserEntity user) {
        return new UserResponse(user.getId(), user.getName());
    }
}
