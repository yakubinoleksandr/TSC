package ua.kpi.expenses.rpc;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Params of get_record and delete_record.
 *
 * @param recordId id of the record
 */
public record RecordIdParams(
        @JsonProperty("record_id")
        @NotNull(message = "record_id is required")
        @Positive(message = "record_id must be greater than 0")
        Long recordId) {
}
