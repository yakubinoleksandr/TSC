package ua.kpi.expenses.rpc;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Params of list_categories.
 *
 * @param userId optional user whose personal categories to include (auditor, admin)
 */
public record ListCategoriesParams(@JsonProperty("user_id") Long userId) {
}
