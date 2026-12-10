package rw.ragis.platform.internal;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import rw.ragis.audit.SecurityEventRecorder;
import rw.ragis.shared.error.FieldValidationException;
import rw.ragis.shared.error.ForbiddenException;
import rw.ragis.shared.error.RagisException;
import rw.ragis.shared.ratelimit.RateLimitedException;
import rw.ragis.shared.web.RequestCorrelation;

/**
 * Converts every failure into an RFC 9457 problem response with a stable {@code code} and the
 * request's {@code correlationId}. Internal details (SQL, stack traces, identifiers) never reach
 * the client; unexpected errors are logged server-side with the correlation id.
 */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final SecurityEventRecorder securityEvents;

    GlobalExceptionHandler(SecurityEventRecorder securityEvents) {
        this.securityEvents = securityEvents;
    }

    @ExceptionHandler(RagisException.class)
    ResponseEntity<ProblemDetail> handleDomain(RagisException ex) {
        if (ex instanceof ForbiddenException) {
            securityEvents.record(SecurityEventRecorder.Type.ACCESS_DENIED, SecurityEventRecorder.Severity.MEDIUM,
                    ex.code());
        }
        if (ex instanceof RateLimitedException limited) {
            // Repeated hits by one account are what enumeration looks like: make them visible.
            securityEvents.record(SecurityEventRecorder.Type.RATE_LIMITED, SecurityEventRecorder.Severity.MEDIUM,
                    limited.policy());
            return ResponseEntity.status(ex.status())
                    .header(HttpHeaders.RETRY_AFTER, String.valueOf(limited.retryAfterSeconds()))
                    .body(baseProblem(ex.status(), ex.code(), ex.getMessage()));
        }
        if (ex instanceof FieldValidationException fieldError) {
            ProblemDetail body = baseProblem(ex.status(), ex.code(), ex.getMessage());
            body.setProperty("errors", List.of(Map.of("field", fieldError.field(), "message", ex.getMessage())));
            return ResponseEntity.status(ex.status()).body(body);
        }
        return problem(ex.status(), ex.code(), ex.getMessage());
    }

    @ExceptionHandler({AccessDeniedException.class, AuthorizationDeniedException.class})
    ResponseEntity<ProblemDetail> handleAccessDenied(RuntimeException ex) {
        securityEvents.record(SecurityEventRecorder.Type.ACCESS_DENIED, SecurityEventRecorder.Severity.MEDIUM,
                "method-security");
        return problem(HttpStatus.FORBIDDEN, "auth.forbidden", "You are not permitted to perform this action.");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> handleStale(OptimisticLockingFailureException ex) {
        return problem(HttpStatus.CONFLICT, "request.stale-version",
                "The record was changed by someone else. Reload it and try again.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> handleIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation (correlationId={}): {}", RequestCorrelation.current(),
                ex.getMostSpecificCause().getClass().getSimpleName());
        return problem(HttpStatus.CONFLICT, "request.integrity-violation",
                "The request conflicts with existing data.");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
        log.error("Unhandled error (correlationId={})", RequestCorrelation.current(), ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "server.error",
                "An unexpected error occurred. Quote the correlation id when contacting support.");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers, HttpStatusCode status,
                                                                  WebRequest request) {
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::fieldError).toList();
        ProblemDetail body = baseProblem(HttpStatus.BAD_REQUEST, "request.validation-failed",
                "One or more fields are invalid.");
        body.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(body);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        // Framework-level errors (malformed JSON, missing params, wrong method...): keep Spring's
        // status, but normalise the body and never echo parser internals.
        HttpStatus status = HttpStatus.resolve(statusCode.value());
        ProblemDetail problem = baseProblem(status == null ? HttpStatus.BAD_REQUEST : status,
                "request.invalid", status != null && status.is4xxClientError()
                        ? "The request could not be processed: " + status.getReasonPhrase() + "."
                        : "The request could not be processed.");
        return ResponseEntity.status(statusCode).headers(headers).body(problem);
    }

    private static Map<String, String> fieldError(FieldError error) {
        return Map.of("field", error.getField(),
                "message", error.getDefaultMessage() == null ? "is invalid" : error.getDefaultMessage());
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String detail) {
        return ResponseEntity.status(status).body(baseProblem(status, code, detail));
    }

    private static ProblemDetail baseProblem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        // Defensive: a code with characters outside the URN alphabet must not break error handling.
        problem.setType(URI.create("urn:ragis:problem:" + code.replaceAll("[^A-Za-z0-9.-]", "-")));
        problem.setProperty("code", code);
        problem.setProperty("correlationId", RequestCorrelation.current());
        return problem;
    }
}
