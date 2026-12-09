package ua.kpi.expenses.common;

/**
 * Thrown when the request conflicts with the current state, e.g. a duplicate name (mapped to HTTP 409).
 */
public class ConflictException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message description of the conflict
     */
    public ConflictException(String message) {
        super(message);
    }
}
