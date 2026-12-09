package ua.kpi.expenses.category;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Category representation returned by the API.
 *
 * @param id     unique identifier
 * @param name   category name
 * @param userId owner id; null for global categories
 */
public record CategoryResponse(Long id, String name, @JsonProperty("user_id") Long userId) {

    static CategoryResponse from(CategoryEntity category) {
        Long ownerId = category.getOwner() == null ? null : category.getOwner().getId();
        return new CategoryResponse(category.getId(), category.getName(), ownerId);
    }
}
