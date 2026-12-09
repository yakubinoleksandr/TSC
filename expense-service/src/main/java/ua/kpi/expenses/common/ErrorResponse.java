package ua.kpi.expenses.common;

/**
 * Standard JSON error body returned by the API.
 *
 * @param error   machine-readable error code
 * @param message human-readable description
 */
public record ErrorResponse(String error, String message) {
}
