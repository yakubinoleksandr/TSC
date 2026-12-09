package ua.kpi.expenses.expense;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Body of POST /record (and params of the JSON-RPC method create_record).
 *
 * @param userId     optional owner of the record; defaults to the caller (only admins may name another user)
 * @param categoryId category of the expense
 * @param createdAt  optional creation time; defaults to the current UTC time
 * @param amount     spent amount, must be positive
 */
public record CreateRecordRequest(
        @JsonProperty("user_id") @Positive(message = "user_id must be greater than 0") Long userId,
        @JsonProperty("category_id") @NotNull(message = "category_id is required") Long categoryId,
        @JsonProperty("created_at") Instant createdAt,
        @NotNull(message = "amount is required")
        @Positive(message = "amount must be greater than 0")
        @Digits(integer = 12, fraction = 2, message = "amount must have at most 2 decimal places")
        BigDecimal amount) {
}
