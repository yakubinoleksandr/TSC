package ua.kpi.expenses.common;

/**
 * Thrown when authentication fails, e.g. wrong credentials (mapped to HTTP 401).
 */
public class UnauthorizedException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message description of the problem
     */
    public UnauthorizedException(String message) {
        super(message);
    }
}
