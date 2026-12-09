package ua.kpi.expenses.category;

import static net.logstash.logback.argument.StructuredArguments.kv;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.kpi.expenses.client.UserServiceClient;
import ua.kpi.expenses.common.ForbiddenException;
import ua.kpi.expenses.common.NotFoundException;
import ua.kpi.expenses.observability.ExpenseMetrics;
import ua.kpi.expenses.security.CurrentUser;
import ua.kpi.expenses.security.Role;

/**
 * Business logic for categories (global and personal) with role and ownership rules.
 */
@Service
public class CategoryService {

    private static final Logger LOG = LoggerFactory.getLogger(CategoryService.class);

    private final CategoryRepository categories;
    private final UserServiceClient userService;
    private final ExpenseMetrics metrics;

    /**
     * Creates the service.
     *
     * @param categories  category repository
     * @param userService gRPC client of the User Service (existence check of owners)
     * @param metrics     business metrics
     */
    public CategoryService(CategoryRepository categories, UserServiceClient userService, ExpenseMetrics metrics) {
        this.categories = categories;
        this.userService = userService;
        this.metrics = metrics;
    }

    /**
     * Creates a global category (admin only).
     *
     * @param actor caller
     * @param name  category name
     * @return created category
     */
    @Transactional
    public CategoryResponse createGlobal(CurrentUser actor, String name) {
        actor.requireAnyRole(Role.ADMIN);
        CategoryEntity saved = categories.save(new CategoryEntity(name.trim(), null));
        metrics.categoryCreated(true);
        LOG.info("Global category created {}", kv("category_id", saved.getId()));
        return CategoryResponse.from(saved);
    }

    /**
     * Creates a personal category. Users create their own; admins may create one for any existing user.
     * Auditors are read-only.
     *
     * @param actor  caller
     * @param name   category name
     * @param userId optional owner, defaults to the caller
     * @return created category
     */
    @Transactional
    public CategoryResponse createPersonal(CurrentUser actor, String name, Long userId) {
        actor.requireAnyRole(Role.USER, Role.ADMIN);
        long ownerId = userId != null ? userId : actor.id();
        if (actor.isUser() && ownerId != actor.id()) {
            throw userNotFound(ownerId);
        }
        if (ownerId != actor.id()) {
            userService.getUser(ownerId, actor.token()).orElseThrow(() -> userNotFound(ownerId));
        }
        CategoryEntity saved = categories.save(new CategoryEntity(name.trim(), ownerId));
        metrics.categoryCreated(false);
        LOG.info("Personal category created {} {}", kv("category_id", saved.getId()), kv("user_id", ownerId));
        return CategoryResponse.from(saved);
    }

    /**
     * Lists the categories the caller may see.
     * A regular user always gets global categories plus their own personal ones.
     * Auditors and admins get global ones, or global plus the personal ones of the requested user.
     *
     * @param actor  caller
     * @param userId optional user whose personal categories to include
     * @return visible categories
     */
    @Transactional(readOnly = true)
    public List<CategoryResponse> findVisible(CurrentUser actor, Long userId) {
        Long effective = userId;
        if (actor.isUser()) {
            if (userId != null && !userId.equals(actor.id())) {
                throw userNotFound(userId);
            }
            effective = actor.id();
        }
        List<CategoryEntity> result = effective == null ? categories.findGlobal() : categories.findVisibleTo(effective);
        return result.stream().map(CategoryResponse::from).toList();
    }

    /**
     * Deletes a category. Global categories can be deleted by admins only (403 for others);
     * personal categories by their owner or an admin (404 for other users); auditors are read-only.
     *
     * @param actor caller
     * @param id    category id
     */
    @Transactional
    public void delete(CurrentUser actor, long id) {
        actor.requireAnyRole(Role.USER, Role.ADMIN);
        CategoryEntity category = categories.findById(id)
                .orElseThrow(() -> new NotFoundException("Category with id " + id + " not found"));
        if (category.getOwnerId() == null) {
            if (!actor.isAdmin()) {
                throw new ForbiddenException("Only administrators can delete global categories");
            }
        } else if (!actor.isAdmin() && !category.getOwnerId().equals(actor.id())) {
            throw new NotFoundException("Category with id " + id + " not found");
        }
        categories.deleteById(id);
    }

    private static NotFoundException userNotFound(long id) {
        return new NotFoundException("User with id " + id + " not found");
    }
}
