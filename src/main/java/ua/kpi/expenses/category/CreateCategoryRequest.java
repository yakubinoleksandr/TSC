package ua.kpi.expenses.category;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /category (personal category).
 *
 * @param name   category name
 * @param userId optional owner; defaults to the caller. Only admins may name another user.
 */
public record CreateCategoryRequest(
        @NotBlank(message = "name must not be blank")
        @Size(max = 100, message = "name must be at most 100 characters long")
        String name,
        @JsonProperty("user_id") @Positive(message = "user_id must be greater than 0") Long userId) {
}
