package ua.kpi.expenses.health;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Body returned by the health endpoints.
 *
 * @param status    probe status ("alive" or "ready")
 * @param database  state of the database dependency (only for readiness, otherwise omitted)
 * @param timestamp current UTC time in ISO-8601 format
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record HealthResponse(String status, String database, String timestamp) {
}
