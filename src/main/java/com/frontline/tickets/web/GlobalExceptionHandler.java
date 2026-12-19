package com.frontline.tickets.web;

import com.frontline.tickets.controller.ClaimController;
import com.frontline.tickets.exception.ConflictException;
import com.frontline.tickets.exception.NotFoundException;

import jakarta.validation.ConstraintViolationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import tools.jackson.databind.DatabindException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    public record ApiError(
            Instant timestamp,
            int status,
            String error,
            String message,
            Map<String, String> fields) {}

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiError> conflict(ConflictException ex) {
        return build(ex, HttpStatus.CONFLICT, ex.getMessage(), Map.of());
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ApiError> notFound(NotFoundException ex) {
        return build(ex, HttpStatus.NOT_FOUND, ex.getMessage(), Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalid(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult()
                .getFieldErrors()
                .forEach(f -> fields.put(f.getField(), f.getDefaultMessage()));
        return build(ex, HttpStatus.BAD_REQUEST, "Invalid request", fields);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> invalid(ConstraintViolationException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getConstraintViolations()
                .forEach(
                        violation ->
                                fields.put(
                                        violation.getPropertyPath().toString(),
                                        violation.getMessage()));
        return build(ex, HttpStatus.BAD_REQUEST, "Invalid request", fields);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiError> missing(MissingRequestHeaderException ex) {
        return invalid(ex, ex.getHeaderName(), "Required");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> malformed(
            MethodArgumentTypeMismatchException ex, HandlerMethod handler) {
        if (handler.getBeanType() != ClaimController.class) {
            throw ex;
        }
        return invalid(
                ex,
                ex.getName(),
                ex.getRequiredType() == UUID.class
                        ? "Expected a canonical UUID"
                        : "Invalid identifier");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> body(
            HttpMessageNotReadableException ex, HandlerMethod handler) {
        if (handler.getBeanType() != ClaimController.class) {
            throw ex;
        }
        String field = "body";
        if (ex.getCause() instanceof DatabindException error && !error.getPath().isEmpty()) {
            String name = error.getPath().getFirst().getPropertyName();
            if (name != null) {
                field = name;
            }
        }
        return invalid(ex, field, "Invalid JSON value");
    }

    private ResponseEntity<ApiError> invalid(Exception ex, String field, String detail) {
        return build(ex, HttpStatus.BAD_REQUEST, "Invalid request", Map.of(field, detail));
    }

    private ResponseEntity<ApiError> build(
            Exception ex, HttpStatus status, String message, Map<String, String> fields) {
        // Binding exception messages can include buyer details or the purchase key.
        LOG.debug(
                "HTTP {} {} fields={} exception={} cause={}",
                status.value(),
                message,
                fields.keySet(),
                ex.getClass().getSimpleName(),
                NestedExceptionUtils.getMostSpecificCause(ex).getClass().getSimpleName());
        return ResponseEntity.status(status)
                .body(
                        new ApiError(
                                Instant.now(),
                                status.value(),
                                status.getReasonPhrase(),
                                message,
                                fields));
    }
}
