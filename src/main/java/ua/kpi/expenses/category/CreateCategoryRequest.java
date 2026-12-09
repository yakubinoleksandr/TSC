package ua.kpi.expenses.category;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /category.
 *
 * @param name   category name
 * @param userId optional owner; when omitted the category is global
 */
public record CreateCategoryRequest(
        @NotBlank(message = "name must not be blank")
        @Size(max = 100, message = "name must be at most 100 characters long")
        String name,
        @JsonProperty("user_id") @Positive(message = "user_id must be greater than 0") Long userId) {
}
