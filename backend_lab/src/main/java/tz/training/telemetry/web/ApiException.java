package tz.training.telemetry.web;

import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * Business error that becomes an RFC 9457 problem+json response.
 * {@code code} is a stable machine-readable string the Flutter app can switch on.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<FieldError> errors;

    public ApiException(HttpStatus status, String code, String detail) {
        this(status, code, detail, List.of());
    }

    public ApiException(HttpStatus status, String code, String detail, List<FieldError> errors) {
        super(detail);
        this.status = status;
        this.code = code;
        this.errors = errors;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
    public List<FieldError> getErrors() { return errors; }

    /** One problem with one field, e.g. {"field":"readings[2].ts","message":"is more than 300 s in the future"}. */
    public record FieldError(String field, String message) {
    }
}
