package ua.kpi.expenses.expense;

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
 * REST endpoints for expense records. Role checks are declared in SecurityConfig.
 */
@RestController
public class ExpenseRecordController {

    private final ExpenseRecordService service;

    /**
     * Creates the controller.
     *
     * @param service record service
     */
    public ExpenseRecordController(ExpenseRecordService service) {
        this.service = service;
    }

    /**
     * GET /record?user_id=X&amp;category_id=Y. At least one parameter is required.
     *
     * @param userId     optional owner filter (users may only use their own id)
     * @param categoryId optional category filter
     * @param jwt        caller's token
     * @return matching records
     */
    @GetMapping("/record")
    public List<ExpenseRecordResponse> list(
            @RequestParam(name = "user_id", required = false) Long userId,
            @RequestParam(name = "category_id", required = false) Long categoryId,
            @AuthenticationPrincipal Jwt jwt) {
        return service.find(CurrentUser.from(jwt), userId, categoryId);
    }

    /**
     * GET /record/{id}.
     *
     * @param id  record id
     * @param jwt caller's token
     * @return the record
     */
    @GetMapping("/record/{id}")
    public ExpenseRecordResponse get(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        return service.getById(CurrentUser.from(jwt), id);
    }

    /**
     * POST /record (user, admin).
     *
     * @param request record data
     * @param jwt     caller's token
     * @return 201 with the created record
     */
    @PostMapping("/record")
    public ResponseEntity<ExpenseRecordResponse> create(@Valid @RequestBody CreateRecordRequest request,
                                                        @AuthenticationPrincipal Jwt jwt) {
        ExpenseRecordResponse record = service.create(CurrentUser.from(jwt), request);
        return ResponseEntity.created(URI.create("/record/" + record.id())).body(record);
    }

    /**
     * DELETE /record/{id} (user: own; admin: any).
     *
     * @param id  record id
     * @param jwt caller's token
     * @return 204 No Content
     */
    @DeleteMapping("/record/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        service.delete(CurrentUser.from(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
