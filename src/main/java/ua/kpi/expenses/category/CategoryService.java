package ua.kpi.expenses.category;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.kpi.expenses.common.ForbiddenException;
import ua.kpi.expenses.common.NotFoundException;
import ua.kpi.expenses.security.CurrentUser;
import ua.kpi.expenses.user.UserEntity;
import ua.kpi.expenses.user.UserRepository;

/**
 * Business logic for categories (global and personal) with ownership rules.
 */
@Service
public class CategoryService {

    private final CategoryRepository categories;
    private final UserRepository users;

    /**
     * Creates the service.
     *
     * @param categories category repository
     * @param users      user repository
     */
    public CategoryService(CategoryRepository categories, UserRepository users) {
        this.categories = categories;
        this.users = users;
    }

    /**
     * Creates a global category (admin only, enforced by the URL rule).
     *
     * @param name category name
     * @return created category
     */
    @Transactional
    public CategoryResponse createGlobal(String name) {
        return CategoryResponse.from(categories.save(new CategoryEntity(name.trim(), null)));
    }

    /**
     * Creates a personal category. Users create their own; admins may create one for any user.
     *
     * @param actor  caller
     * @param name   category name
     * @param userId optional owner, defaults to the caller
     * @return created category
     */
    @Transactional
    public CategoryResponse createPersonal(CurrentUser actor, String name, Long userId) {
        long ownerId = userId != null ? userId : actor.id();
        if (actor.isUser() && ownerId != actor.id()) {
            throw userNotFound(ownerId);
        }
        UserEntity owner = users.findById(ownerId).orElseThrow(() -> userNotFound(ownerId));
        return CategoryResponse.from(categories.save(new CategoryEntity(name.trim(), owner)));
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
        List<CategoryEntity> result;
        if (effective == null) {
            result = categories.findGlobal();
        } else {
            if (!users.existsById(effective)) {
                throw userNotFound(effective);
            }
            result = categories.findVisibleTo(effective);
        }
        return result.stream().map(CategoryResponse::from).toList();
    }

    /**
     * Deletes a category. Global categories can be deleted by admins only (403 for others);
     * personal categories by their owner or an admin (404 for everybody else).
     *
     * @param actor caller
     * @param id    category id
     */
    @Transactional
    public void delete(CurrentUser actor, long id) {
        CategoryEntity category = categories.findById(id)
                .orElseThrow(() -> new NotFoundException("Category with id " + id + " not found"));
        if (category.getOwner() == null) {
            if (!actor.isAdmin()) {
                throw new ForbiddenException("Only administrators can delete global categories");
            }
        } else if (!actor.isAdmin() && !category.getOwner().getId().equals(actor.id())) {
            throw new NotFoundException("Category with id " + id + " not found");
        }
        categories.deleteById(id);
    }

    private static NotFoundException userNotFound(long id) {
        return new NotFoundException("User with id " + id + " not found");
    }
}
