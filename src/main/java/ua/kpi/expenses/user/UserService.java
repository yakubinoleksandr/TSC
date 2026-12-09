package ua.kpi.expenses.user;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.kpi.expenses.common.NotFoundException;
import ua.kpi.expenses.security.CurrentUser;

/**
 * Business logic for users. Registration lives in the auth package.
 */
@Service
public class UserService {

    private final UserRepository users;

    /**
     * Creates the service.
     *
     * @param users user repository
     */
    public UserService(UserRepository users) {
        this.users = users;
    }

    /**
     * Lists all users (the URL rule restricts this to auditors and admins).
     *
     * @return users ordered by id
     */
    @Transactional(readOnly = true)
    public List<UserResponse> findAll() {
        return users.findAll().stream().map(UserResponse::from).toList();
    }

    /**
     * Returns a user. Regular users can only see themselves; for others the answer is 404.
     *
     * @param actor caller
     * @param id    requested user id
     * @return the user
     */
    @Transactional(readOnly = true)
    public UserResponse getById(CurrentUser actor, long id) {
        if (actor.isUser() && !actor.id().equals(id)) {
            throw notFound(id);
        }
        return users.findById(id).map(UserResponse::from).orElseThrow(() -> notFound(id));
    }

    /**
     * Changes the role of a user (admin only, enforced by the URL rule).
     *
     * @param id   user id
     * @param role new role
     * @return updated user
     */
    @Transactional
    public UserResponse changeRole(long id, Role role) {
        UserEntity user = users.findById(id).orElseThrow(() -> notFound(id));
        user.setRole(role);
        return UserResponse.from(users.save(user));
    }

    /**
     * Deletes a user; the database cascades the delete to personal categories and records.
     *
     * @param id user id
     */
    @Transactional
    public void delete(long id) {
        if (!users.existsById(id)) {
            throw notFound(id);
        }
        users.deleteById(id);
    }

    private static NotFoundException notFound(long id) {
        return new NotFoundException("User with id " + id + " not found");
    }
}
