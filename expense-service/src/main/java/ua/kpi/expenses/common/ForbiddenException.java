package ua.kpi.expenses.common;

/**
 * Thrown when the resource exists but is not available to the caller (mapped to HTTP 403).
 */
public class ForbiddenException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message description of the problem
     */
    public ForbiddenException(String message) {
        super(message);
    }
}
