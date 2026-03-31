package com.messenger.exception;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    // =================================================================
    // 🔹 gRPC EXCEPTIONS
    // =================================================================
    @ExceptionHandler(StatusRuntimeException.class)
    public void handleGrpcException(StatusRuntimeException ex) {
        // gRPC ошибки обрабатываются в самом gRPC сервисе
        logGrpcError(ex);
    }

    // =================================================================
    // 🔹 VALIDATION ERRORS (400 Bad Request)
    // =================================================================
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationExceptions(
            MethodArgumentNotValidException ex
    ) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, errorMessage);
        });

        ErrorResponse response = ErrorResponse.builder()
                .errorId(UUID.randomUUID().toString())
                .timestamp(Instant.now())
                .status(HttpStatus.BAD_REQUEST.value())
                .error("BAD_REQUEST")
                .message("Validation failed")
                .details(errors)
                .traceId(MDC.get("trace_id"))
                .build();

        log.warn("Validation error: {}", errors);
        return ResponseEntity.badRequest().body(response);
    }

    // =================================================================
    // 🔹 BUSINESS LOGIC ERRORS (400 Bad Request)
    // =================================================================
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgumentException(
            IllegalArgumentException ex
    ) {
        ErrorResponse response = ErrorResponse.builder()
                .errorId(UUID.randomUUID().toString())
                .timestamp(Instant.now())
                .status(HttpStatus.BAD_REQUEST.value())
                .error("INVALID_ARGUMENT")
                .message(ex.getMessage())
                .traceId(MDC.get("trace_id"))
                .build();

        log.warn("Invalid argument: {}", ex.getMessage());
        return ResponseEntity.badRequest().body(response);
    }

    // =================================================================
    // 🔹 SECURITY ERRORS (401/403)
    // =================================================================
    @ExceptionHandler(AuthenticationCredentialsNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleAuthenticationException(
            AuthenticationCredentialsNotFoundException ex
    ) {
        ErrorResponse response = ErrorResponse.builder()
                .errorId(UUID.randomUUID().toString())
                .timestamp(Instant.now())
                .status(HttpStatus.UNAUTHORIZED.value())
                .error("UNAUTHORIZED")
                .message("Authentication required")
                .traceId(MDC.get("trace_id"))
                .build();

        log.warn("Authentication failed: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDeniedException(
            AccessDeniedException ex
    ) {
        ErrorResponse response = ErrorResponse.builder()
                .errorId(UUID.randomUUID().toString())
                .timestamp(Instant.now())
                .status(HttpStatus.FORBIDDEN.value())
                .error("FORBIDDEN")
                .message("Access denied")
                .traceId(MDC.get("trace_id"))
                .build();

        log.warn("Access denied: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
    }

    // =================================================================
    // 🔹 NOT FOUND (404)
    // =================================================================
    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleUserNotFoundException(
            UserNotFoundException ex
    ) {
        ErrorResponse response = ErrorResponse.builder()
                .errorId(UUID.randomUUID().toString())
                .timestamp(Instant.now())
                .status(HttpStatus.NOT_FOUND.value())
                .error("NOT_FOUND")
                .message(ex.getMessage())
                .traceId(MDC.get("trace_id"))
                .build();

        log.warn("User not found: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    // =================================================================
    // 🔹 GENERIC SERVER ERRORS (500)
    // =================================================================
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericException(Exception ex) {
        String errorId = UUID.randomUUID().toString();

        ErrorResponse response = ErrorResponse.builder()
                .errorId(errorId)
                .timestamp(Instant.now())
                .status(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .error("INTERNAL_SERVER_ERROR")
                .message("An unexpected error occurred")
                .traceId(MDC.get("trace_id"))
                .build();

        // ✅ Логируем полную ошибку для дебага, но клиенту не показываем
        log.error("Unexpected error [errorId={}]", errorId, ex);

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(response);
    }

    // =================================================================
    // 🔹 HELPER METHODS
    // =================================================================
    private void logGrpcError(StatusRuntimeException ex) {
        Status.Code code = ex.getStatus().getCode();
        String description = ex.getStatus().getDescription();

        if (code == Status.Code.INVALID_ARGUMENT || code == Status.Code.NOT_FOUND) {
            log.warn("gRPC error {}: {}", code, description);
        } else if (code == Status.Code.UNAUTHENTICATED || code == Status.Code.PERMISSION_DENIED) {
            log.warn("gRPC security error {}: {}", code, description);
        } else {
            log.error("gRPC unexpected error [code={}]", code, ex);
        }
    }

    // =================================================================
    // 🔹 DATA INTEGRITY ERRORS (409 Conflict)
    // =================================================================
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(
            DataIntegrityViolationException ex
    ) {
        String message = "Data integrity violation";
        String rootCause = ex.getMostSpecificCause().getMessage();

        if (rootCause.contains("users_username_key")) {
            message = "Username already exists";
        } else if (rootCause.contains("users_phone_key")) {
            message = "Phone number already registered";
        } else if (rootCause.contains("users_email_key")) {
            message = "Email already registered";
        }

        ErrorResponse response = ErrorResponse.builder()
                .errorId(UUID.randomUUID().toString())
                .timestamp(Instant.now())
                .status(HttpStatus.CONFLICT.value())  // 409
                .error("CONFLICT")
                .message(message)
                .traceId(MDC.get("trace_id"))
                .build();

        log.warn("Data integrity violation: {}", message);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }
}