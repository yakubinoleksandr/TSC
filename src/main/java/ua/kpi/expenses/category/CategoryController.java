package ua.kpi.expenses.category;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ua.kpi.expenses.security.CurrentUser;

/**
 * REST endpoints for categories. Role checks are declared in SecurityConfig.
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
     * GET /category[?user_id=X] (all roles).
     *
     * @param userId optional user whose personal categories to include (auditor, admin)
     * @param jwt    caller's token
     * @return visible categories
     */
    @GetMapping("/category")
    public List<CategoryResponse> list(@RequestParam(name = "user_id", required = false) Long userId,
                                       @AuthenticationPrincipal Jwt jwt) {
        return service.findVisible(CurrentUser.from(jwt), userId);
    }

    /**
     * POST /category/global (admin).
     *
     * @param request category data
     * @return 201 with the created global category
     */
    @PostMapping("/category/global")
    public ResponseEntity<CategoryResponse> createGlobal(@Valid @RequestBody CreateGlobalCategoryRequest request) {
        CategoryResponse category = service.createGlobal(request.name());
        return ResponseEntity.created(URI.create("/category/" + category.id())).body(category);
    }

    /**
     * POST /category (user: own category; admin: any user's category).
     *
     * @param request category data
     * @param jwt     caller's token
     * @return 201 with the created personal category
     */
    @PostMapping("/category")
    public ResponseEntity<CategoryResponse> createPersonal(@Valid @RequestBody CreateCategoryRequest request,
                                                           @AuthenticationPrincipal Jwt jwt) {
        CategoryResponse category = service.createPersonal(CurrentUser.from(jwt), request.name(), request.userId());
        return ResponseEntity.created(URI.create("/category/" + category.id())).body(category);
    }

    /**
     * DELETE /category/{id} (user: own personal; admin: any).
     *
     * @param id  category id
     * @param jwt caller's token
     * @return 204 No Content
     */
    @DeleteMapping("/category/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        service.delete(CurrentUser.from(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
