package ua.kpi.expenses.user;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.kpi.expenses.common.NotFoundException;

/**
 * Business logic for users.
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
     * Creates a user.
     *
     * @param name user name
     * @return created user
     */
    @Transactional
    public UserResponse create(String name) {
        return UserResponse.from(users.save(new UserEntity(name.trim())));
    }

    /**
     * Lists all users.
     *
     * @return users ordered by id
     */
    @Transactional(readOnly = true)
    public List<UserResponse> findAll() {
        return users.findAll().stream().map(UserResponse::from).toList();
    }

    /**
     * Returns a user or fails with 404.
     *
     * @param id user id
     * @return the user
     */
    @Transactional(readOnly = true)
    public UserResponse getById(long id) {
        return users.findById(id)
                .map(UserResponse::from)
                .orElseThrow(() -> new NotFoundException("User with id " + id + " not found"));
    }

    /**
     * Deletes a user; the database cascades the delete to personal categories and records.
     *
     * @param id user id
     */
    @Transactional
    public void delete(long id) {
        if (!users.existsById(id)) {
            throw new NotFoundException("User with id " + id + " not found");
        }
        users.deleteById(id);
    }
}
