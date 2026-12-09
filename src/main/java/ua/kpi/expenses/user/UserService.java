package ua.kpi.expenses.user;

import java.util.List;
import org.springframework.stereotype.Service;
import ua.kpi.expenses.common.NotFoundException;
import ua.kpi.expenses.expense.ExpenseRecordRepository;

/**
 * Business logic for users.
 */
@Service
public class UserService {

    private final UserRepository users;
    private final ExpenseRecordRepository records;

    /**
     * Creates the service.
     *
     * @param users   user storage
     * @param records record storage (used for cascade delete)
     */
    public UserService(UserRepository users, ExpenseRecordRepository records) {
        this.users = users;
        this.records = records;
    }

    /**
     * Creates a user.
     *
     * @param name user name
     * @return created user
     */
    public User create(String name) {
        return users.save(name.trim());
    }

    /**
     * Lists all users.
     *
     * @return users
     */
    public List<User> findAll() {
        return users.findAll();
    }

    /**
     * Returns a user or fails with 404.
     *
     * @param id user id
     * @return the user
     */
    public User getById(long id) {
        return users.findById(id)
                .orElseThrow(() -> new NotFoundException("User with id " + id + " not found"));
    }

    /**
     * Deletes a user together with all of their records.
     *
     * @param id user id
     */
    public void delete(long id) {
        if (!users.deleteById(id)) {
            throw new NotFoundException("User with id " + id + " not found");
        }
        records.deleteByUserId(id);
    }
}
