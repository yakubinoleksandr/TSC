package ua.kpi.expenses.category;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of POST /category.
 *
 * @param name category name
 */
public record CreateCategoryRequest(@NotBlank(message = "name must not be blank") String name) {
}
