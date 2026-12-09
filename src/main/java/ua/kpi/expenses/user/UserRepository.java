package ua.kpi.expenses.user;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data repository for users.
 */
public interface UserRepository extends JpaRepository<UserEntity, Long> {
}
