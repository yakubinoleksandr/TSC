package ua.kpi.expenses.rpc;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Params of list_records (at least one filter is required, as in GET /record).
 *
 * @param userId     optional owner filter
 * @param categoryId optional category filter
 */
public record ListRecordsParams(
        @JsonProperty("user_id") Long userId,
        @JsonProperty("category_id") Long categoryId) {
}
