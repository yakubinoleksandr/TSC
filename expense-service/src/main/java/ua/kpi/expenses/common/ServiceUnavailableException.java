package ua.kpi.expenses.common;

/**
 * Thrown when a dependency (the User Service) cannot be reached in time (mapped to HTTP 503).
 */
public class ServiceUnavailableException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message description of the problem
     */
    public ServiceUnavailableException(String message) {
        super(message);
    }
}
