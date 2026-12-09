package ua.kpi.expenses.common;

import jakarta.validation.ConstraintViolationException;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Converts exceptions into the standard JSON error format.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final String INVALID_REQUEST = "invalid_request";

    /**
     * Handles missing resources.
     *
     * @param ex the exception
     * @return 404 response
     */
    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, "not_found", ex.getMessage());
    }

    /**
     * Handles a token that the User Service rejected.
     *
     * @param ex the exception
     * @return 401 response
     */
    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ErrorResponse> handleUnauthorized(UnauthorizedException ex) {
        return build(HttpStatus.UNAUTHORIZED, "unauthorized", ex.getMessage());
    }

    /**
     * Handles operations that the caller's role does not allow.
     *
     * @param ex the exception
     * @return 403 response
     */
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ErrorResponse> handleForbidden(ForbiddenException ex) {
        return build(HttpStatus.FORBIDDEN, "forbidden", ex.getMessage());
    }

    /**
     * Handles an unreachable User Service.
     *
     * @param ex the exception
     * @return 503 response
     */
    @ExceptionHandler(ServiceUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleServiceUnavailable(ServiceUnavailableException ex) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "service_unavailable", ex.getMessage());
    }

    /**
     * Handles business-level bad requests.
     *
     * @param ex the exception
     * @return 400 response
     */
    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ErrorResponse> handleBadRequest(BadRequestException ex) {
        return build(HttpStatus.BAD_REQUEST, INVALID_REQUEST, ex.getMessage());
    }

    /**
     * Handles failed bean validation of request bodies.
     *
     * @param ex the exception
     * @return 400 response listing all violations
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        return build(HttpStatus.BAD_REQUEST, INVALID_REQUEST, message);
    }

    /**
     * Handles constraint violations raised by the persistence layer (entity validation).
     *
     * @param ex the exception
     * @return 400 response listing all violations
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {
        String message = ex.getConstraintViolations().stream()
                .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        return build(HttpStatus.BAD_REQUEST, INVALID_REQUEST, message);
    }

    /**
     * Handles unreadable (malformed) JSON bodies.
     *
     * @param ex the exception
     * @return 400 response
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return build(HttpStatus.BAD_REQUEST, INVALID_REQUEST, "Request body is missing or malformed JSON");
    }

    /**
     * Handles parameters of the wrong type (for example a non-numeric id).
     *
     * @param ex the exception
     * @return 400 response
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return build(HttpStatus.BAD_REQUEST, INVALID_REQUEST,
                "Parameter '" + ex.getName() + "' has invalid value '" + ex.getValue() + "'");
    }

    private static ResponseEntity<ErrorResponse> build(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(code, message));
    }
}
