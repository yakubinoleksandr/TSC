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
import org.springframework.web.bind.annotation.RequestParam;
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
     * GET /category[?user_id=X]. Without user_id only global categories are returned;
     * with user_id the global categories plus the personal ones of that user.
     *
     * @param userId optional user id
     * @return visible categories
     */
    @GetMapping("/category")
    public List<CategoryResponse> list(@RequestParam(name = "user_id", required = false) Long userId) {
        return service.findVisible(userId);
    }

    /**
     * POST /category.
     *
     * @param request category data (optional user_id makes the category personal)
     * @return 201 with the created category
     */
    @PostMapping("/category")
    public ResponseEntity<CategoryResponse> create(@Valid @RequestBody CreateCategoryRequest request) {
        CategoryResponse category = service.create(request.name(), request.userId());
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
