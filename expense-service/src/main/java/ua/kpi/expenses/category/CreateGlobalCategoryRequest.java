package ua.kpi.expenses.category;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /category/global.
 *
 * @param name category name
 */
public record CreateGlobalCategoryRequest(
        @NotBlank(message = "name must not be blank")
        @Size(max = 100, message = "name must be at most 100 characters long")
        String name) {
}
