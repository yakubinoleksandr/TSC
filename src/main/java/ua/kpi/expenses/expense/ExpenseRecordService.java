package ua.kpi.expenses.expense;

import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.kpi.expenses.category.CategoryEntity;
import ua.kpi.expenses.category.CategoryRepository;
import ua.kpi.expenses.common.BadRequestException;
import ua.kpi.expenses.common.NotFoundException;
import ua.kpi.expenses.security.CurrentUser;
import ua.kpi.expenses.user.UserEntity;
import ua.kpi.expenses.user.UserRepository;

/**
 * Business logic for expense records with ownership rules.
 * Regular users only ever see and change their own data; foreign data yields 404.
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
     * Creates a record. The category must be global or personal to the record's owner.
     *
     * @param actor   caller (user or admin; auditors are rejected by the URL rule)
     * @param request record data
     * @return created record
     */
    @Transactional
    public ExpenseRecordResponse create(CurrentUser actor, CreateRecordRequest request) {
        long ownerId = request.userId() != null ? request.userId() : actor.id();
        if (actor.isUser() && ownerId != actor.id()) {
            throw userNotFound(ownerId);
        }
        UserEntity user = users.findById(ownerId).orElseThrow(() -> userNotFound(ownerId));
        CategoryEntity category = categories.findById(request.categoryId())
                .filter(c -> c.isVisibleTo(user.getId()))
                .orElseThrow(() -> new NotFoundException(
                        "Category with id " + request.categoryId() + " not found"));
        Instant createdAt = request.createdAt() != null ? request.createdAt() : Instant.now();
        ExpenseRecordEntity saved = records.save(
                new ExpenseRecordEntity(user, category, createdAt, request.amount()));
        return ExpenseRecordResponse.from(saved);
    }

    /**
     * Returns a record. Users get 404 for records of other users.
     *
     * @param actor caller
     * @param id    record id
     * @return the record
     */
    @Transactional(readOnly = true)
    public ExpenseRecordResponse getById(CurrentUser actor, long id) {
        return records.findById(id)
                .filter(r -> canAccess(actor, r))
                .map(ExpenseRecordResponse::from)
                .orElseThrow(() -> recordNotFound(id));
    }

    /**
     * Filters records. At least one filter is mandatory. Users are always restricted to their own records.
     *
     * @param actor      caller
     * @param userId     optional owner filter
     * @param categoryId optional category filter
     * @return matching records
     */
    @Transactional(readOnly = true)
    public List<ExpenseRecordResponse> find(CurrentUser actor, Long userId, Long categoryId) {
        if (userId == null && categoryId == null) {
            throw new BadRequestException(
                    "At least one query parameter ('user_id' or 'category_id') is required for filtration");
        }
        Long effectiveUser = userId;
        if (actor.isUser()) {
            if (userId != null && !userId.equals(actor.id())) {
                throw userNotFound(userId);
            }
            effectiveUser = actor.id();
        }
        List<ExpenseRecordEntity> found;
        if (effectiveUser != null && categoryId != null) {
            found = records.findByUserIdAndCategoryIdOrderById(effectiveUser, categoryId);
        } else if (effectiveUser != null) {
            found = records.findByUserIdOrderById(effectiveUser);
        } else {
            found = records.findByCategoryIdOrderById(categoryId);
        }
        return found.stream().map(ExpenseRecordResponse::from).toList();
    }

    /**
     * Deletes a record (user: own records; admin: any; auditors are rejected by the URL rule).
     *
     * @param actor caller
     * @param id    record id
     */
    @Transactional
    public void delete(CurrentUser actor, long id) {
        ExpenseRecordEntity record = records.findById(id)
                .filter(r -> canAccess(actor, r))
                .orElseThrow(() -> recordNotFound(id));
        records.delete(record);
    }

    private static boolean canAccess(CurrentUser actor, ExpenseRecordEntity record) {
        return !actor.isUser() || record.getUser().getId().equals(actor.id());
    }

    private static NotFoundException userNotFound(long id) {
        return new NotFoundException("User with id " + id + " not found");
    }

    private static NotFoundException recordNotFound(long id) {
        return new NotFoundException("Record with id " + id + " not found");
    }
}
