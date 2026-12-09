package ua.kpi.expenses.expense;

import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.kpi.expenses.category.CategoryEntity;
import ua.kpi.expenses.category.CategoryRepository;
import ua.kpi.expenses.client.UserServiceClient;
import ua.kpi.expenses.common.BadRequestException;
import ua.kpi.expenses.common.NotFoundException;
import ua.kpi.expenses.security.CurrentUser;
import ua.kpi.expenses.security.Role;

/**
 * Business logic for expense records with role and ownership rules.
 * Regular users only ever see and change their own data; foreign data yields 404.
 * The existence of the record's owner is verified with the User Service over gRPC.
 */
@Service
public class ExpenseRecordService {

    private final ExpenseRecordRepository records;
    private final CategoryRepository categories;
    private final UserServiceClient userService;

    /**
     * Creates the service.
     *
     * @param records     record repository
     * @param categories  category repository
     * @param userService gRPC client of the User Service
     */
    public ExpenseRecordService(ExpenseRecordRepository records, CategoryRepository categories,
                                UserServiceClient userService) {
        this.records = records;
        this.categories = categories;
        this.userService = userService;
    }

    /**
     * Creates a record. The category must be global or personal to the record's owner, and the owner must
     * exist in the User Service (checked with a gRPC call that carries the caller's token in metadata).
     * Auditors are read-only.
     *
     * @param actor   caller
     * @param request record data
     * @return created record
     */
    @Transactional
    public ExpenseRecordResponse create(CurrentUser actor, CreateRecordRequest request) {
        actor.requireAnyRole(Role.USER, Role.ADMIN);
        long ownerId = request.userId() != null ? request.userId() : actor.id();
        if (actor.isUser() && ownerId != actor.id()) {
            throw userNotFound(ownerId);
        }
        userService.getUser(ownerId, actor.token()).orElseThrow(() -> userNotFound(ownerId));
        CategoryEntity category = categories.findById(request.categoryId())
                .filter(c -> c.isVisibleTo(ownerId))
                .orElseThrow(() -> new NotFoundException(
                        "Category with id " + request.categoryId() + " not found"));
        Instant createdAt = request.createdAt() != null ? request.createdAt() : Instant.now();
        ExpenseRecordEntity saved = records.save(
                new ExpenseRecordEntity(ownerId, category, createdAt, request.amount()));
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
     * Deletes a record (user: own records; admin: any; auditors are read-only).
     *
     * @param actor caller
     * @param id    record id
     */
    @Transactional
    public void delete(CurrentUser actor, long id) {
        actor.requireAnyRole(Role.USER, Role.ADMIN);
        ExpenseRecordEntity record = records.findById(id)
                .filter(r -> canAccess(actor, r))
                .orElseThrow(() -> recordNotFound(id));
        records.delete(record);
    }

    private static boolean canAccess(CurrentUser actor, ExpenseRecordEntity record) {
        return !actor.isUser() || record.getUserId().equals(actor.id());
    }

    private static NotFoundException userNotFound(long id) {
        return new NotFoundException("User with id " + id + " not found");
    }

    private static NotFoundException recordNotFound(long id) {
        return new NotFoundException("Record with id " + id + " not found");
    }
}
