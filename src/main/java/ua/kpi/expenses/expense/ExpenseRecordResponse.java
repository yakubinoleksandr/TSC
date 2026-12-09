package ua.kpi.expenses.expense;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Record representation returned by the API.
 *
 * @param id         unique identifier
 * @param userId     owner of the record
 * @param categoryId category of the expense
 * @param createdAt  creation time (ISO-8601, UTC)
 * @param amount     spent amount
 */
public record ExpenseRecordResponse(
        Long id,
        @JsonProperty("user_id") Long userId,
        @JsonProperty("category_id") Long categoryId,
        @JsonProperty("created_at") Instant createdAt,
        BigDecimal amount) {

    static ExpenseRecordResponse from(ExpenseRecordEntity record) {
        return new ExpenseRecordResponse(record.getId(), record.getUser().getId(),
                record.getCategory().getId(), record.getCreatedAt(), record.getAmount());
    }
}
