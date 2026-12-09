package ua.kpi.expenses.common;

/**
 * Thrown when a requested resource does not exist (mapped to HTTP 404).
 */
public class NotFoundException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message description of the missing resource
     */
    public NotFoundException(String message) {
        super(message);
    }
}
