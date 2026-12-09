package ua.kpi.expenses.expense;

import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.kpi.expenses.category.CategoryEntity;
import ua.kpi.expenses.category.CategoryRepository;
import ua.kpi.expenses.common.BadRequestException;
import ua.kpi.expenses.common.ForbiddenException;
import ua.kpi.expenses.common.NotFoundException;
import ua.kpi.expenses.user.UserEntity;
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
     * @param records    record repository
     * @param users      user repository
     * @param categories category repository
     */
    public ExpenseRecordService(ExpenseRecordRepository records, UserRepository users,
                                CategoryRepository categories) {
        this.records = records;
        this.users = users;
        this.categories = categories;
    }

    /**
     * Creates a record. The category must be global or personal to the same user.
     *
     * @param request record data
     * @return created record
     */
    @Transactional
    public ExpenseRecordResponse create(CreateRecordRequest request) {
        UserEntity user = users.findById(request.userId())
                .orElseThrow(() -> new NotFoundException("User with id " + request.userId() + " not found"));
        CategoryEntity category = categories.findById(request.categoryId())
                .orElseThrow(() -> new NotFoundException(
                        "Category with id " + request.categoryId() + " not found"));
        if (!category.isVisibleTo(user.getId())) {
            throw new ForbiddenException("Category with id " + category.getId()
                    + " is personal and belongs to another user");
        }
        Instant createdAt = request.createdAt() != null ? request.createdAt() : Instant.now();
        ExpenseRecordEntity saved = records.save(
                new ExpenseRecordEntity(user, category, createdAt, request.amount()));
        return ExpenseRecordResponse.from(saved);
    }

    /**
     * Returns a record or fails with 404.
     *
     * @param id record id
     * @return the record
     */
    @Transactional(readOnly = true)
    public ExpenseRecordResponse getById(long id) {
        return records.findById(id)
                .map(ExpenseRecordResponse::from)
                .orElseThrow(() -> new NotFoundException("Record with id " + id + " not found"));
    }

    /**
     * Filters records. At least one filter is mandatory.
     *
     * @param userId     optional owner filter
     * @param categoryId optional category filter
     * @return matching records
     */
    @Transactional(readOnly = true)
    public List<ExpenseRecordResponse> find(Long userId, Long categoryId) {
        List<ExpenseRecordEntity> found;
        if (userId == null && categoryId == null) {
            throw new BadRequestException(
                    "At least one query parameter ('user_id' or 'category_id') is required for filtration");
        } else if (userId != null && categoryId != null) {
            found = records.findByUserIdAndCategoryIdOrderById(userId, categoryId);
        } else if (userId != null) {
            found = records.findByUserIdOrderById(userId);
        } else {
            found = records.findByCategoryIdOrderById(categoryId);
        }
        return found.stream().map(ExpenseRecordResponse::from).toList();
    }

    /**
     * Deletes a record.
     *
     * @param id record id
     */
    @Transactional
    public void delete(long id) {
        if (!records.existsById(id)) {
            throw new NotFoundException("Record with id " + id + " not found");
        }
        records.deleteById(id);
    }
}
