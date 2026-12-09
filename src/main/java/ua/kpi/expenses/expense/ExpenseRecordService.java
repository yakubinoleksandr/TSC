package ua.kpi.expenses.expense;

import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import ua.kpi.expenses.category.CategoryRepository;
import ua.kpi.expenses.common.BadRequestException;
import ua.kpi.expenses.common.NotFoundException;
import ua.kpi.expenses.user.UserRepository;

/**
 * Business logic for expense records.
 */
@Service
public class ExpenseRecordService {

    private final ExpenseRecordRepository records;
    private final UserRepository users;
    private final CategoryRepository categories;

    /**
     * Creates the service.
     *
     * @param records    record storage
     * @param users      user storage (reference check)
     * @param categories category storage (reference check)
     */
    public ExpenseRecordService(ExpenseRecordRepository records, UserRepository users,
                                CategoryRepository categories) {
        this.records = records;
        this.users = users;
        this.categories = categories;
    }

    /**
     * Creates a record after checking that the user and the category exist.
     *
     * @param request record data
     * @return created record
     */
    public ExpenseRecord create(CreateRecordRequest request) {
        if (!users.existsById(request.userId())) {
            throw new NotFoundException("User with id " + request.userId() + " not found");
        }
        if (!categories.existsById(request.categoryId())) {
            throw new NotFoundException("Category with id " + request.categoryId() + " not found");
        }
        Instant createdAt = request.createdAt() != null ? request.createdAt() : Instant.now();
        return records.save(request.userId(), request.categoryId(), createdAt, request.amount());
    }

    /**
     * Returns a record or fails with 404.
     *
     * @param id record id
     * @return the record
     */
    public ExpenseRecord getById(long id) {
        return records.findById(id)
                .orElseThrow(() -> new NotFoundException("Record with id " + id + " not found"));
    }

    /**
     * Filters records. At least one filter is mandatory.
     *
     * @param userId     optional owner filter
     * @param categoryId optional category filter
     * @return matching records
     */
    public List<ExpenseRecord> find(Long userId, Long categoryId) {
        if (userId == null && categoryId == null) {
            throw new BadRequestException(
                    "At least one query parameter ('user_id' or 'category_id') is required for filtration");
        }
        return records.find(userId, categoryId);
    }

    /**
     * Deletes a record.
     *
     * @param id record id
     */
    public void delete(long id) {
        if (!records.deleteById(id)) {
            throw new NotFoundException("Record with id " + id + " not found");
        }
    }
}
