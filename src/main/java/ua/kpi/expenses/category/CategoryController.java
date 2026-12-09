package ua.kpi.expenses.category;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for categories.
 */
@RestController
public class CategoryController {

    private final CategoryService service;

    /**
     * Creates the controller.
     *
     * @param service category service
     */
    public CategoryController(CategoryService service) {
        this.service = service;
    }

    /**
     * GET /category.
     *
     * @return all categories
     */
    @GetMapping("/category")
    public List<Category> list() {
        return service.findAll();
    }

    /**
     * POST /category.
     *
     * @param request category data
     * @return 201 with the created category
     */
    @PostMapping("/category")
    public ResponseEntity<Category> create(@Valid @RequestBody CreateCategoryRequest request) {
        Category category = service.create(request.name());
        return ResponseEntity.created(URI.create("/category/" + category.id())).body(category);
    }

    /**
     * DELETE /category/{id}.
     *
     * @param id category id
     * @return 204 No Content
     */
    @DeleteMapping("/category/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
