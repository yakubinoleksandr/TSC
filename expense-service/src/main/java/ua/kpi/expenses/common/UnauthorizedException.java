package ua.kpi.expenses.common;

/**
 * Thrown when the User Service rejects the caller's token (mapped to HTTP 401).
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
