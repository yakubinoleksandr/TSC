package ua.kpi.expenses.expense;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data repository for expense records.
 */
public interface ExpenseRecordRepository extends JpaRepository<ExpenseRecordEntity, Long> {

    /**
     * Finds records of a user.
     *
     * @param userId user id
     * @return records ordered by id
     */
    List<ExpenseRecordEntity> findByUserIdOrderById(Long userId);

    /**
     * Finds records of a category.
     *
     * @param categoryId category id
     * @return records ordered by id
     */
    List<ExpenseRecordEntity> findByCategoryIdOrderById(Long categoryId);

    /**
     * Finds records of a user in a category.
     *
     * @param userId     user id
     * @param categoryId category id
     * @return records ordered by id
     */
    List<ExpenseRecordEntity> findByUserIdAndCategoryIdOrderById(Long userId, Long categoryId);
}
