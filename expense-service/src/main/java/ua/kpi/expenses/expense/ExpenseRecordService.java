package ua.kpi.expenses.expense;

import static net.logstash.logback.argument.StructuredArguments.kv;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.kpi.expenses.category.CategoryEntity;
import ua.kpi.expenses.category.CategoryRepository;
import ua.kpi.expenses.client.UserServiceClient;
import ua.kpi.expenses.common.BadRequestException;
import ua.kpi.expenses.common.NotFoundException;
import ua.kpi.expenses.observability.ExpenseMetrics;
import ua.kpi.expenses.security.CurrentUser;
import ua.kpi.expenses.security.Role;

/**
 * Business logic for expense records with role and ownership rules.
 * Regular users only ever see and change their own data; foreign data yields 404.
 * The existence of the record's owner is verified with the User Service over gRPC.
 * Creating a record is wrapped in a business span; the gRPC and JDBC spans of the OpenTelemetry agent
 * become its children.
 */
@Service
public class ExpenseRecordService {

    private static final Logger LOG = LoggerFactory.getLogger(ExpenseRecordService.class);
    private static final AttributeKey<Long> OWNER_ID = AttributeKey.longKey("expense.owner_id");
    private static final AttributeKey<Long> CATEGORY_ID = AttributeKey.longKey("expense.category_id");
    private static final AttributeKey<Long> RECORD_ID = AttributeKey.longKey("expense.record_id");
    private static final AttributeKey<Double> AMOUNT = AttributeKey.doubleKey("expense.amount");

    private final ExpenseRecordRepository records;
    private final CategoryRepository categories;
    private final UserServiceClient userService;
    private final Tracer tracer;
    private final ExpenseMetrics metrics;

    /**
     * Creates the service.
     *
     * @param records     record repository
     * @param categories  category repository
     * @param userService gRPC client of the User Service
     * @param tracer      tracer for business spans
     * @param metrics     business metrics
     */
    public ExpenseRecordService(ExpenseRecordRepository records, CategoryRepository categories,
                                UserServiceClient userService, Tracer tracer, ExpenseMetrics metrics) {
        this.records = records;
        this.categories = categories;
        this.userService = userService;
        this.tracer = tracer;
        this.metrics = metrics;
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
        Span span = tracer.spanBuilder("ExpenseRecordService.create").startSpan();
        try (Scope ignored = span.makeCurrent()) {
            actor.requireAnyRole(Role.USER, Role.ADMIN);
            long ownerId = request.userId() != null ? request.userId() : actor.id();
            span.setAttribute(OWNER_ID, ownerId);
            span.setAttribute(CATEGORY_ID, request.categoryId());
            if (request.amount() != null) {
                span.setAttribute(AMOUNT, request.amount().doubleValue());
            }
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
            span.setAttribute(RECORD_ID, saved.getId());
            metrics.recordCreated(request.amount(), category.getOwnerId() == null);
            LOG.info("Expense record created {} {} {} {}", kv("record_id", saved.getId()),
                    kv("user_id", ownerId), kv("category_id", category.getId()), kv("amount", request.amount()));
            return ExpenseRecordResponse.from(saved);
        } catch (RuntimeException ex) {
            span.recordException(ex);
            span.setStatus(StatusCode.ERROR, ex.getClass().getSimpleName());
            LOG.warn("Expense record was not created {}", kv("reason", ex.getMessage()));
            throw ex;
        } finally {
            span.end();
        }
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
        metrics.recordDeleted();
        LOG.info("Expense record deleted {}", kv("record_id", id));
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
