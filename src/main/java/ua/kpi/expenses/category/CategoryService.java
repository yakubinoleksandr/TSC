package ua.kpi.expenses.category;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.kpi.expenses.common.NotFoundException;
import ua.kpi.expenses.user.UserEntity;
import ua.kpi.expenses.user.UserRepository;

/**
 * Business logic for categories (global and personal).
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
     * Creates a global category (no owner) or a personal one (owner given).
     *
     * @param name   category name
     * @param userId optional owner id
     * @return created category
     */
    @Transactional
    public CategoryResponse create(String name, Long userId) {
        UserEntity owner = null;
        if (userId != null) {
            owner = users.findById(userId)
                    .orElseThrow(() -> new NotFoundException("User with id " + userId + " not found"));
        }
        return CategoryResponse.from(categories.save(new CategoryEntity(name.trim(), owner)));
    }

    /**
     * Lists categories visible to the caller.
     *
     * @param userId optional user id; when null only global categories are returned,
     *               otherwise global categories plus the personal ones of that user
     * @return visible categories
     */
    @Transactional(readOnly = true)
    public List<CategoryResponse> findVisible(Long userId) {
        List<CategoryEntity> result;
        if (userId == null) {
            result = categories.findGlobal();
        } else {
            if (!users.existsById(userId)) {
                throw new NotFoundException("User with id " + userId + " not found");
            }
            result = categories.findVisibleTo(userId);
        }
        return result.stream().map(CategoryResponse::from).toList();
    }

    /**
     * Deletes a category; the database cascades the delete to its records.
     *
     * @param id category id
     */
    @Transactional
    public void delete(long id) {
        if (!categories.existsById(id)) {
            throw new NotFoundException("Category with id " + id + " not found");
        }
        categories.deleteById(id);
    }
}
