package ua.kpi.expenses.expense;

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
 * REST endpoints for expense records.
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
     * @param userId     optional owner filter
     * @param categoryId optional category filter
     * @return matching records
     */
    @GetMapping("/record")
    public List<ExpenseRecordResponse> list(
            @RequestParam(name = "user_id", required = false) Long userId,
            @RequestParam(name = "category_id", required = false) Long categoryId) {
        return service.find(userId, categoryId);
    }

    /**
     * GET /record/{id}.
     *
     * @param id record id
     * @return the record
     */
    @GetMapping("/record/{id}")
    public ExpenseRecordResponse get(@PathVariable long id) {
        return service.getById(id);
    }

    /**
     * POST /record.
     *
     * @param request record data
     * @return 201 with the created record
     */
    @PostMapping("/record")
    public ResponseEntity<ExpenseRecordResponse> create(@Valid @RequestBody CreateRecordRequest request) {
        ExpenseRecordResponse record = service.create(request);
        return ResponseEntity.created(URI.create("/record/" + record.id())).body(record);
    }

    /**
     * DELETE /record/{id}.
     *
     * @param id record id
     * @return 204 No Content
     */
    @DeleteMapping("/record/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
