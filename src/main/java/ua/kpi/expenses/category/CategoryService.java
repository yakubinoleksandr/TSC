package ua.kpi.expenses.category;

import java.util.List;
import org.springframework.stereotype.Service;
import ua.kpi.expenses.common.NotFoundException;
import ua.kpi.expenses.expense.ExpenseRecordRepository;

/**
 * Business logic for categories.
 */
@Service
public class CategoryService {

    private final CategoryRepository categories;
    private final ExpenseRecordRepository records;

    /**
     * Creates the service.
     *
     * @param categories category storage
     * @param records    record storage (used for cascade delete)
     */
    public CategoryService(CategoryRepository categories, ExpenseRecordRepository records) {
        this.categories = categories;
        this.records = records;
    }

    /**
     * Creates a category.
     *
     * @param name category name
     * @return created category
     */
    public Category create(String name) {
        return categories.save(name.trim());
    }

    /**
     * Lists all categories.
     *
     * @return categories
     */
    public List<Category> findAll() {
        return categories.findAll();
    }

    /**
     * Deletes a category together with all records that use it.
     *
     * @param id category id
     */
    public void delete(long id) {
        if (!categories.deleteById(id)) {
            throw new NotFoundException("Category with id " + id + " not found");
        }
        records.deleteByCategoryId(id);
    }
}
