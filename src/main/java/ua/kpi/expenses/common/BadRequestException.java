package ua.kpi.expenses.common;

/**
 * Thrown when a request is syntactically valid but semantically wrong (mapped to HTTP 400).
 */
public class BadRequestException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message description of the problem
     */
    public BadRequestException(String message) {
        super(message);
    }
}
