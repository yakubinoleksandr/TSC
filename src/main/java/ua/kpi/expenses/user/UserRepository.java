package ua.kpi.expenses.user;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Repository;

/**
 * In-memory storage of users.
 */
@Repository
public class UserRepository {

    private final ConcurrentSkipListMap<Long, User> storage = new ConcurrentSkipListMap<>();
    private final AtomicLong sequence = new AtomicLong();

    /**
     * Stores a new user and assigns an id.
     *
     * @param name user name
     * @return saved user
     */
    public User save(String name) {
        long id = sequence.incrementAndGet();
        User user = new User(id, name);
        storage.put(id, user);
        return user;
    }

    /**
     * Returns all users ordered by id.
     *
     * @return list of users
     */
    public List<User> findAll() {
        return List.copyOf(storage.values());
    }

    /**
     * Finds a user by id.
     *
     * @param id user id
     * @return the user, if present
     */
    public Optional<User> findById(long id) {
        return Optional.ofNullable(storage.get(id));
    }

    /**
     * Checks whether a user exists.
     *
     * @param id user id
     * @return true if present
     */
    public boolean existsById(long id) {
        return storage.containsKey(id);
    }

    /**
     * Removes a user.
     *
     * @param id user id
     * @return true if the user existed
     */
    public boolean deleteById(long id) {
        return storage.remove(id) != null;
    }
}
