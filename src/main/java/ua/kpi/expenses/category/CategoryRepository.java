package ua.kpi.expenses.category;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Repository;

/**
 * In-memory storage of categories.
 */
@Repository
public class CategoryRepository {

    private final ConcurrentSkipListMap<Long, Category> storage = new ConcurrentSkipListMap<>();
    private final AtomicLong sequence = new AtomicLong();

    /**
     * Stores a new category and assigns an id.
     *
     * @param name category name
     * @return saved category
     */
    public Category save(String name) {
        long id = sequence.incrementAndGet();
        Category category = new Category(id, name);
        storage.put(id, category);
        return category;
    }

    /**
     * Returns all categories ordered by id.
     *
     * @return list of categories
     */
    public List<Category> findAll() {
        return List.copyOf(storage.values());
    }

    /**
     * Finds a category by id.
     *
     * @param id category id
     * @return the category, if present
     */
    public Optional<Category> findById(long id) {
        return Optional.ofNullable(storage.get(id));
    }

    /**
     * Checks whether a category exists.
     *
     * @param id category id
     * @return true if present
     */
    public boolean existsById(long id) {
        return storage.containsKey(id);
    }

    /**
     * Removes a category.
     *
     * @param id category id
     * @return true if the category existed
     */
    public boolean deleteById(long id) {
        return storage.remove(id) != null;
    }
}
