package io.github.yagogefaell.asaltamontes.common.exceptions;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.MDC;
import org.hibernate.query.sqm.UnknownPathException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.NonNull;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestCookieException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import io.github.yagogefaell.asaltamontes.common.i18n.ServerMessages;
import io.github.yagogefaell.asaltamontes.infrastructure.logging.RequestIdFilter;
import io.sentry.Sentry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex,
                                        HttpServletRequest request) {

        Map<String, String> fields = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        FieldError::getDefaultMessage,
                        (a, b) -> a
                ));

        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "Validation error",
                "One or more fields are invalid",
                request,
                fields
        );
    }

    @ExceptionHandler(MultipleFieldConflictException.class)
    public ProblemDetail handleConflict(MultipleFieldConflictException ex,
                                        HttpServletRequest request) {
        Map<String, String> errors = ex.getErrors();
        if (ex.getErrorKeys() != null) {
            Locale locale = ServerMessages.locale(request);
            Map<String, String> localized = new LinkedHashMap<>();
            ex.getErrorKeys().forEach((field, key) -> localized.put(field, ServerMessages.get(locale, key)));
            errors = localized;
        }
        String detail = ServerMessages.get(request, "error.fields");
        if (errors != null && !errors.isEmpty()) {
            detail = errors.values().iterator().next();
        }
        return buildProblem(
                HttpStatus.CONFLICT,
                "Conflict",
                detail,
                request,
                errors
        );
    }

    @ExceptionHandler(InvalidUsernameOrPasswordException.class)
    public ProblemDetail handleInvalidUsernameOrPassword(InvalidUsernameOrPasswordException ex, HttpServletRequest request) {
        return buildProblem(HttpStatus.UNAUTHORIZED, "Unauthorized", text(ex, request), request, null);
    }

    @ExceptionHandler(InvalidTokenException.class)
    public ProblemDetail handleInvalidToken(InvalidTokenException ex, HttpServletRequest request) {
        return buildProblem(HttpStatus.UNAUTHORIZED, "Unauthorized", text(ex, request), request, null);
    }

    @ExceptionHandler(UserNotFoundException.class)
    public ProblemDetail handleUserNotFound(UserNotFoundException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.NOT_FOUND, "Not Found", text(ex, req), req, null);
    }

    // ----- Domain exceptions: each base class covers its subclasses (e.g. AlreadyFollowingException -> 409) -----

    @ExceptionHandler(IncompleteEventException.class)
    public ProblemDetail handleIncompleteEvent(IncompleteEventException ex, HttpServletRequest req) {
        Locale locale = ServerMessages.locale(req);
        ProblemDetail problem = buildProblem(HttpStatus.UNPROCESSABLE_ENTITY, "Unprocessable Entity", ex.getMessage(locale), req,
                ex.getMessages(locale));
        problem.setProperty("code", "EVENT_INCOMPLETE");
        problem.setProperty("missing", ex.getCodes());
        return problem;
    }

    /** T78 (D-062): a code, so a client can tell it from any other 409 and keep the event as a draft. */
    @ExceptionHandler(OpenEventsLimitException.class)
    public ProblemDetail handleOpenEventsLimit(OpenEventsLimitException ex, HttpServletRequest req) {
        ProblemDetail problem = buildProblem(HttpStatus.CONFLICT, "Conflict", text(ex, req), req, null);
        problem.setProperty("code", "OPEN_EVENTS_LIMIT");
        return problem;
    }

        @ExceptionHandler(BadRequestException.class)
    public ProblemDetail handleBadRequest(BadRequestException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.BAD_REQUEST, "Bad Request", text(ex, req), req, null);
    }

    @ExceptionHandler(EmailNotVerifiedException.class)
    public ProblemDetail handleEmailNotVerified(EmailNotVerifiedException ex, HttpServletRequest req) {
        ProblemDetail problem = buildProblem(HttpStatus.FORBIDDEN, "Forbidden", text(ex, req), req, null);
        problem.setProperty("code", "EMAIL_NOT_VERIFIED");
        return problem;
    }

    @ExceptionHandler(InvalidGoogleSignupException.class)
    public ProblemDetail handleInvalidGoogleSignup(InvalidGoogleSignupException ex, HttpServletRequest req) {
        ProblemDetail problem = buildProblem(HttpStatus.BAD_REQUEST, "Bad Request", text(ex, req), req, null);
        problem.setProperty("code", "GOOGLE_SIGNUP_INVALID");
        return problem;
    }

    @ExceptionHandler(TermsNotAcceptedException.class)
    public ProblemDetail handleTermsNotAccepted(TermsNotAcceptedException ex, HttpServletRequest req) {
        ProblemDetail problem = buildProblem(HttpStatus.BAD_REQUEST, "Bad Request", text(ex, req), req, null);
        problem.setProperty("code", "TERMS_REQUIRED");
        return problem;
    }

    @ExceptionHandler(InvalidInviteException.class)
    public ProblemDetail handleInvalidInvite(InvalidInviteException ex, HttpServletRequest req) {
        ProblemDetail problem = buildProblem(HttpStatus.BAD_REQUEST, "Bad Request", text(ex, req), req, null);
        problem.setProperty("code", "INVITE_INVALID");
        return problem;
    }

    @ExceptionHandler(ForbiddenException.class)
    public ProblemDetail handleForbidden(ForbiddenException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.FORBIDDEN, "Forbidden", text(ex, req), req, null);
    }

    @ExceptionHandler(NotFoundException.class)
    public ProblemDetail handleNotFound(NotFoundException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.NOT_FOUND, "Not Found", text(ex, req), req, null);
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleDomainConflict(ConflictException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.CONFLICT, "Conflict", text(ex, req), req, null);
    }

    @ExceptionHandler(PayloadTooLargeException.class)
    public ProblemDetail handlePayloadTooLarge(PayloadTooLargeException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.PAYLOAD_TOO_LARGE, "Payload Too Large", text(ex, req), req, null);
    }

    /** Spring's own multipart limit (spring.servlet.multipart.max-file-size), thrown before the controller runs. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleMaxUploadSize(MaxUploadSizeExceededException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.PAYLOAD_TOO_LARGE, "Payload Too Large", ServerMessages.get(req, "error.upload.tooLarge"), req, null);
    }

    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<ProblemDetail> handleTooManyRequests(TooManyRequestsException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(buildProblem(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests", text(ex, req), req, null));
    }

    // ----- Spring MVC / Security exceptions that would otherwise end up in the generic 500 -----

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class,
            MissingRequestCookieException.class,
            ConstraintViolationException.class,
            PropertyReferenceException.class
    })
    public ProblemDetail handleMalformedRequest(Exception ex, HttpServletRequest req) {
        log.debug("Malformed request on {} {}: {}", req.getMethod(), req.getRequestURI(), ex.getMessage());
        return buildProblem(HttpStatus.BAD_REQUEST, "Bad Request", ServerMessages.get(req, "error.request.invalid"), req, null);
    }

    /** An unknown {@code ?sort=} property ends up in the JPQL of @Query methods and Hibernate rejects the path. */
    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    public ProblemDetail handleInvalidDataAccessApiUsage(InvalidDataAccessApiUsageException ex, HttpServletRequest req) {
        Throwable cause = ex.getCause();
        while (cause != null && !(cause instanceof UnknownPathException)) {
            cause = cause.getCause();
        }
        if (cause != null) {
            log.warn("Unknown property in query on {} {} (invalid sort?): {}", req.getMethod(), req.getRequestURI(),
                    cause.getMessage());
            return buildProblem(HttpStatus.BAD_REQUEST, "Bad Request", ServerMessages.get(req, "error.sort.invalid"), req, null);
        }
        return handleGeneric(ex, req);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail handleNoResource(NoResourceFoundException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.NOT_FOUND, "Not Found", ServerMessages.get(req, "error.notFound"), req, null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ProblemDetail handleMethodNotSupported(HttpRequestMethodNotSupportedException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.METHOD_NOT_ALLOWED, "Method Not Allowed", ex.getMessage(), req, null);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ProblemDetail handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported Media Type", ex.getMessage(), req, null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.FORBIDDEN, "Forbidden", ServerMessages.get(req, "error.forbidden"), req, null);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthentication(AuthenticationException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.UNAUTHORIZED, "Unauthorized", ServerMessages.get(req, "error.unauthenticated"), req, null);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleGeneric(Exception ex, HttpServletRequest req) {
        log.error("Unexpected error on {} {}", req.getMethod(), req.getRequestURI(), ex);
        // The only path to Sentry (T27b): unexpected errors, never 4xx. No-op without SENTRY_DSN; scrubbed before sending
        Sentry.captureException(ex);
        return buildProblem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error", ServerMessages.get(req, "error.unexpected"), req, null);
    }

    /** Two people saved the same thing at once (@Version): the second one has to reload (T15a). */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLocking(ObjectOptimisticLockingFailureException ex, HttpServletRequest req) {
        log.info("Concurrent update on {} {}: {}", req.getMethod(), req.getRequestURI(), ex.getMessage());
        return buildProblem(HttpStatus.CONFLICT, "Conflict",
                ServerMessages.get(req, "error.concurrentUpdate"), req, null);
    }

    /** The unique name of a community: the index of V4, and the constraint of databases created by V1. */
    private static final java.util.Set<String> COMMUNITY_NAME_CONSTRAINTS = java.util.Set.of("ux_communities_name_lower", "uk_communities_name");

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException ex, 
                                                    HttpServletRequest request) {
        // Never log the driver message: PostgreSQL appends "Key (col)=(value)" (username, email...). BUG-117
        String constraint = ex.getCause() instanceof org.hibernate.exception.ConstraintViolationException cve
                ? cve.getConstraintName() : null;
        log.warn("Data integrity violation on {} {}: constraint={}", request.getMethod(), request.getRequestURI(),
                constraint != null ? constraint : "unknown");
        // BUG-158: two communities with the same name at once both pass the service check; the unique index catches the
        // second one, and she is told what the service would have said
        String detail = constraint != null && COMMUNITY_NAME_CONSTRAINTS.contains(constraint.toLowerCase(java.util.Locale.ROOT))
                ? ServerMessages.get(request, "community.name.taken")
                : ServerMessages.get(request, "error.dataConflict");
        return buildProblem(HttpStatus.CONFLICT, "Data Integrity Violation", detail, request, null);
    }

    /** The text of a domain error in the language of the request (T131c); a plain text as it came. */
    private static String text(LocalizedException ex, HttpServletRequest req) {
        return ex.getMessageKey() == null ? ex.getMessage() : ServerMessages.get(ServerMessages.locale(req), ex.getMessageKey());
    }

    private ProblemDetail buildProblem(@NonNull HttpStatus status, String title, String detail, HttpServletRequest req, Map<String, ?> errors) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setDetail(detail);
        problem.setProperty("path", req.getRequestURI());
        problem.setProperty("timestamp", Instant.now());
        String requestId = MDC.get(RequestIdFilter.MDC_KEY);
        if (requestId != null) {
            problem.setProperty("requestId", requestId);
        }
        if (errors != null) {
            problem.setProperty("errors", errors);
        }
        return problem;
    }
}
