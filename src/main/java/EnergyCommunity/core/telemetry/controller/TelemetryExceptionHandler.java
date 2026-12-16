package EnergyCommunity.core.telemetry.controller;

import EnergyCommunity.core.telemetry.service.HouseNotFoundException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.Map;

/**
 * Translates telemetry domain and validation exceptions into structured HTTP responses.
 */
@RestControllerAdvice(assignableTypes = DefaultTelemetryAPI.class)
@Profile("telemetry")
public class TelemetryExceptionHandler {

    @ExceptionHandler(HouseNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleHouseNotFound(HouseNotFoundException ex) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler({
            IllegalArgumentException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<Map<String, Object>> handleBadRequest(Exception ex) {
        return buildError(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    private static ResponseEntity<Map<String, Object>> buildError(HttpStatus status, String message) {
        Map<String, Object> body = Map.of(
                "timestamp", Instant.now().toString(),
                "status", status.value(),
                "error", status.getReasonPhrase(),
                "message", message != null ? message : status.getReasonPhrase()
        );
        return ResponseEntity.status(status).body(body);
    }
}
