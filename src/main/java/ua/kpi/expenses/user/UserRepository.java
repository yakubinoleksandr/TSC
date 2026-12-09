package ua.kpi.expenses.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data repository for users.
 */
public interface UserRepository extends JpaRepository<UserEntity, Long> {

    /**
     * Finds a user by login, ignoring case.
     *
     * @param name login
     * @return the user, if present
     */
    Optional<UserEntity> findByNameIgnoreCase(String name);

    /**
     * Checks whether a login is already taken, ignoring case.
     *
     * @param name login
     * @return true if taken
     */
    boolean existsByNameIgnoreCase(String name);
}
