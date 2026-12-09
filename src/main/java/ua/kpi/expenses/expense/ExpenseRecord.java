package ua.kpi.expenses.expense;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Expense record entity.
 *
 * @param id         unique identifier
 * @param userId     owner of the record
 * @param categoryId category of the expense
 * @param createdAt  creation time (ISO-8601, UTC)
 * @param amount     spent amount
 */
public record ExpenseRecord(
        Long id,
        @JsonProperty("user_id") Long userId,
        @JsonProperty("category_id") Long categoryId,
        @JsonProperty("created_at") Instant createdAt,
        BigDecimal amount) {
}
