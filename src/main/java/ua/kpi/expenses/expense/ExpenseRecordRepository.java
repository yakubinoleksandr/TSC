package ua.kpi.expenses.expense;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Repository;

/**
 * In-memory storage of expense records.
 */
@Repository
public class ExpenseRecordRepository {

    private final ConcurrentSkipListMap<Long, ExpenseRecord> storage = new ConcurrentSkipListMap<>();
    private final AtomicLong sequence = new AtomicLong();

    /**
     * Stores a new record and assigns an id.
     *
     * @param userId     owner
     * @param categoryId category
     * @param createdAt  creation time
     * @param amount     amount
     * @return saved record
     */
    public ExpenseRecord save(long userId, long categoryId, Instant createdAt, BigDecimal amount) {
        long id = sequence.incrementAndGet();
        ExpenseRecord record = new ExpenseRecord(id, userId, categoryId, createdAt, amount);
        storage.put(id, record);
        return record;
    }

    /**
     * Finds a record by id.
     *
     * @param id record id
     * @return the record, if present
     */
    public Optional<ExpenseRecord> findById(long id) {
        return Optional.ofNullable(storage.get(id));
    }

    /**
     * Finds records matching the given filters; a null filter matches everything.
     *
     * @param userId     optional owner filter
     * @param categoryId optional category filter
     * @return matching records ordered by id
     */
    public List<ExpenseRecord> find(Long userId, Long categoryId) {
        return storage.values().stream()
                .filter(r -> userId == null || r.userId().equals(userId))
                .filter(r -> categoryId == null || r.categoryId().equals(categoryId))
                .toList();
    }

    /**
     * Removes a record.
     *
     * @param id record id
     * @return true if the record existed
     */
    public boolean deleteById(long id) {
        return storage.remove(id) != null;
    }

    /**
     * Removes all records of a user.
     *
     * @param userId user id
     */
    public void deleteByUserId(long userId) {
        storage.values().removeIf(r -> r.userId() == userId);
    }

    /**
     * Removes all records of a category.
     *
     * @param categoryId category id
     */
    public void deleteByCategoryId(long categoryId) {
        storage.values().removeIf(r -> r.categoryId() == categoryId);
    }
}
