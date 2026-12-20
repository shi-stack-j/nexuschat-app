package com.shiv.chat_bakend.exception;

import com.shiv.chat_bakend.dto.error.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    public static final String DUPLICATE_USER_ID_MESSAGE = "This user ID is already registered.";
    public static final String DUPLICATE_EMAIL_MESSAGE = "This email address is already registered.";
    public static final String DUPLICATE_PHONE_MESSAGE = "This mobile number is already registered.";

    private static final int MYSQL_DUPLICATE_KEY_ERROR = 1062;
    private static final int MYSQL_NOT_NULL_ERROR = 1048;
    private static final int MYSQL_DATA_TOO_LONG_ERROR = 1406;

    private static final Pattern MYSQL_FOR_KEY_PATTERN = Pattern.compile("for key\\s+'([^']+)'", Pattern.CASE_INSENSITIVE);
    private static final Pattern USER_EN_AUTO_UK_PATTERN = Pattern.compile("^user_en\\.uk[a-z0-9_]+$");
    private static final Pattern CONVERSATION_EN_AUTO_UK_PATTERN = Pattern.compile("^conversation_en\\.uk[a-z0-9_]+$");
    private static final Pattern REACTION_EN_AUTO_UK_PATTERN = Pattern.compile("^message_reaction_en\\.uk[a-z0-9_]+$");
    private static final Pattern USER_BLOCKS_AUTO_UK_PATTERN = Pattern.compile("^user_blocks\\.uk[a-z0-9_]+$");
    private static final Pattern MEDIA_EN_AUTO_UK_PATTERN = Pattern.compile("^media_en\\.uk[a-z0-9_]+$");

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateResource(
            DuplicateResourceException ex,
            HttpServletRequest request
    ) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleResourceNotFound(
            ResourceNotFoundException ex,
            HttpServletRequest request
    ) {
        return buildResponse(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNoResourceFound(
            NoResourceFoundException ex,
            HttpServletRequest request
    ) {
        return buildResponse(HttpStatus.NOT_FOUND, "The requested resource was not found.", request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrityViolation(
            DataIntegrityViolationException ex,
            HttpServletRequest request
    ) {
        IntegrityMapping mapping = classifyDataIntegrityViolation(ex);
        log.warn("Data integrity violation on {}: mappedStatus={}", request.getRequestURI(), mapping.status().value());
        return buildResponse(mapping.status(), mapping.message(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        List<String> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .filter(msg -> msg != null && !msg.isBlank())
                .map(String::trim)
                .distinct()
                .toList();

        if (errors.isEmpty()) {
            errors = ex.getBindingResult().getGlobalErrors().stream()
                    .map(err -> err.getDefaultMessage())
                    .filter(msg -> msg != null && !msg.isBlank())
                    .map(String::trim)
                    .distinct()
                    .toList();
        }

        String summary = errors.isEmpty()
                ? "Invalid request. Please check your input and try again."
                : String.join("; ", errors);

        return buildResponse(HttpStatus.BAD_REQUEST, summary, request, errors);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(
            ConstraintViolationException ex,
            HttpServletRequest request
    ) {
        List<String> errors = ex.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .filter(msg -> msg != null && !msg.isBlank())
                .map(String::trim)
                .distinct()
                .toList();

        String summary = errors.isEmpty()
                ? "Invalid request. Please check your input and try again."
                : String.join("; ", errors);

        return buildResponse(HttpStatus.BAD_REQUEST, summary, request, errors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpServletRequest request
    ) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Malformed or unreadable request body.", request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request
    ) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Invalid parameter value.", request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParam(
            MissingServletRequestParameterException ex,
            HttpServletRequest request
    ) {
        return buildResponse(
                HttpStatus.BAD_REQUEST,
                "Required request parameter is missing: " + ex.getParameterName(),
                request
        );
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingHeader(
            MissingRequestHeaderException ex,
            HttpServletRequest request
    ) {
        return buildResponse(
                HttpStatus.BAD_REQUEST,
                "Required request header is missing: " + ex.getHeaderName(),
                request
        );
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ApiErrorResponse> handleRateLimitExceeded(
            RateLimitExceededException ex,
            HttpServletRequest request
    ) {
        return buildResponse(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalArgument(
            IllegalArgumentException ex,
            HttpServletRequest request
    ) {
        String message = (ex.getMessage() == null || ex.getMessage().isBlank())
                ? "Invalid request. Please check your input and try again."
                : ex.getMessage();
        return buildResponse(HttpStatus.BAD_REQUEST, message, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(
            AccessDeniedException ex,
            HttpServletRequest request
    ) {
        return buildResponse(
                HttpStatus.FORBIDDEN,
                "You do not have permission to perform this action.",
                request
        );
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthenticationException(
            AuthenticationException ex,
            HttpServletRequest request
    ) {
        String message;
        if (ex instanceof BadCredentialsException) {
            message = "Invalid user ID or password.";
        } else if (ex instanceof DisabledException || ex instanceof LockedException) {
            message = "This account is inactive or unavailable.";
        } else {
            message = "Authentication failed.";
        }
        return buildResponse(HttpStatus.UNAUTHORIZED, message, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpectedException(
            Exception ex,
            HttpServletRequest request
    ) {
        log.error("Unhandled exception on {}", request.getRequestURI(), ex);
        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Something went wrong on the server. Please try again later.",
                request
        );
    }

    /**
     * Checks strictly whether a DataIntegrityViolationException (or cause chain)
     * represents a uniqueness violation on {@code user_en.user_id}.
     * Unrelated constraints (PRIMARY key, NOT NULL, FK, truncation, other tables) return false.
     */
    public static boolean isUserIdUniqueConstraintViolation(Throwable throwable) {
        if (throwable == null) {
            return false;
        }
        ConstraintInspection inspection = inspectConstraintCause(throwable);
        if (!inspection.isDuplicateKey()) {
            return false;
        }
        return isUserIdConstraintKey(inspection.constraintKey());
    }

    public static boolean isEmailUniqueConstraintViolation(Throwable throwable) {
        if (throwable == null) return false;
        ConstraintInspection inspection = inspectConstraintCause(throwable);
        if (!inspection.isDuplicateKey() || inspection.constraintKey() == null) return false;
        String key = inspection.constraintKey();
        return key.equals("uk_user_en_email") || key.endsWith(".uk_user_en_email") || key.equals("user_en.email");
    }

    public static boolean isPhoneUniqueConstraintViolation(Throwable throwable) {
        if (throwable == null) return false;
        ConstraintInspection inspection = inspectConstraintCause(throwable);
        if (!inspection.isDuplicateKey() || inspection.constraintKey() == null) return false;
        String key = inspection.constraintKey();
        return key.equals("uk_user_en_phone_number") || key.endsWith(".uk_user_en_phone_number") || key.equals("user_en.phone_number");
    }

    private static IntegrityMapping classifyDataIntegrityViolation(DataIntegrityViolationException ex) {
        ConstraintInspection inspection = inspectConstraintCause(ex);

        if (inspection.mysqlErrorCode() != null
                && (inspection.mysqlErrorCode() == MYSQL_NOT_NULL_ERROR
                || inspection.mysqlErrorCode() == MYSQL_DATA_TOO_LONG_ERROR)) {
            return new IntegrityMapping(HttpStatus.BAD_REQUEST, "Invalid or incomplete data provided.");
        }

        if (inspection.isDuplicateKey()) {
            String key = inspection.constraintKey();
            if (isEmailUniqueConstraintViolation(ex)) {
                return new IntegrityMapping(HttpStatus.CONFLICT, DUPLICATE_EMAIL_MESSAGE);
            }
            if (isPhoneUniqueConstraintViolation(ex)) {
                return new IntegrityMapping(HttpStatus.CONFLICT, DUPLICATE_PHONE_MESSAGE);
            }
            if (isUserIdConstraintKey(key)) {
                return new IntegrityMapping(HttpStatus.CONFLICT, DUPLICATE_USER_ID_MESSAGE);
            }
            if (key != null) {
                if (key.equals("uk_conversation_user_pair")
                        || key.endsWith(".uk_conversation_user_pair")
                        || CONVERSATION_EN_AUTO_UK_PATTERN.matcher(key).matches()) {
                    return new IntegrityMapping(HttpStatus.CONFLICT, "This conversation already exists.");
                }
                if (key.equals("uk_message_reaction_user")
                        || key.endsWith(".uk_message_reaction_user")
                        || REACTION_EN_AUTO_UK_PATTERN.matcher(key).matches()) {
                    return new IntegrityMapping(HttpStatus.CONFLICT, "You have already reacted to this message.");
                }
                if (key.equals("uk_blocker_blocked")
                        || key.endsWith(".uk_blocker_blocked")
                        || USER_BLOCKS_AUTO_UK_PATTERN.matcher(key).matches()) {
                    return new IntegrityMapping(HttpStatus.CONFLICT, "This user is already blocked.");
                }
                if (key.equals("uk_media_en_storage_key")
                        || key.endsWith(".uk_media_en_storage_key")
                        || MEDIA_EN_AUTO_UK_PATTERN.matcher(key).matches()) {
                    return new IntegrityMapping(HttpStatus.CONFLICT, "This media file already exists.");
                }
            }
            return new IntegrityMapping(HttpStatus.CONFLICT, "A record with this value already exists.");
        }

        return new IntegrityMapping(
                HttpStatus.CONFLICT,
                "The request could not be completed due to a data conflict."
        );
    }

    private static boolean isUserIdConstraintKey(String normalizedKey) {
        if (normalizedKey == null || normalizedKey.isBlank()) {
            return false;
        }
        if (normalizedKey.equals("primary") || normalizedKey.endsWith(".primary")) {
            return false;
        }
        if (normalizedKey.equals("uk_user_en_email") || normalizedKey.endsWith(".uk_user_en_email")
                || normalizedKey.equals("uk_user_en_phone_number") || normalizedKey.endsWith(".uk_user_en_phone_number")) {
            return false;
        }
        if (normalizedKey.equals("uk_user_en_user_id") || normalizedKey.endsWith(".uk_user_en_user_id")) {
            return true;
        }
        if (normalizedKey.equals("user_en.user_id")) {
            return true;
        }
        return USER_EN_AUTO_UK_PATTERN.matcher(normalizedKey).matches();
    }

    private static ConstraintInspection inspectConstraintCause(Throwable throwable) {
        Integer mysqlErrorCode = null;
        String constraintKey = null;
        boolean mentionsDuplicate = false;

        Throwable current = throwable;
        int depth = 0;
        while (current != null && depth < 15) {
            if (current instanceof SQLException sqlEx && mysqlErrorCode == null && sqlEx.getErrorCode() != 0) {
                mysqlErrorCode = sqlEx.getErrorCode();
            }
            if (current instanceof org.hibernate.exception.ConstraintViolationException hibEx
                    && constraintKey == null
                    && hibEx.getConstraintName() != null
                    && !hibEx.getConstraintName().isBlank()) {
                constraintKey = hibEx.getConstraintName().trim().toLowerCase(Locale.ROOT);
            }

            String msg = current.getMessage();
            if (msg != null && !msg.isBlank()) {
                String lower = msg.toLowerCase(Locale.ROOT);
                if (lower.contains("duplicate entry")
                        || lower.contains("unique constraint")
                        || lower.contains("unique index")) {
                    mentionsDuplicate = true;
                }
                if (constraintKey == null) {
                    Matcher matcher = MYSQL_FOR_KEY_PATTERN.matcher(msg);
                    if (matcher.find()) {
                        constraintKey = matcher.group(1).trim().toLowerCase(Locale.ROOT);
                    }
                }
            }

            current = current.getCause();
            depth++;
        }

        boolean isDuplicateKey = (mysqlErrorCode != null && mysqlErrorCode == MYSQL_DUPLICATE_KEY_ERROR)
                || ((mysqlErrorCode == null || mysqlErrorCode == 0) && mentionsDuplicate);

        return new ConstraintInspection(mysqlErrorCode, isDuplicateKey, constraintKey);
    }

    private ResponseEntity<ApiErrorResponse> buildResponse(
            HttpStatus status,
            String message,
            HttpServletRequest request
    ) {
        return buildResponse(status, message, request, null);
    }

    private ResponseEntity<ApiErrorResponse> buildResponse(
            HttpStatus status,
            String message,
            HttpServletRequest request,
            List<String> errors
    ) {
        String path = request != null ? request.getRequestURI() : "";
        ApiErrorResponse body = ApiErrorResponse.of(
                status.value(),
                status.getReasonPhrase(),
                message,
                path,
                errors
        );
        return ResponseEntity.status(status).body(body);
    }

    private record IntegrityMapping(HttpStatus status, String message) {}

    private record ConstraintInspection(Integer mysqlErrorCode, boolean isDuplicateKey, String constraintKey) {}
}
