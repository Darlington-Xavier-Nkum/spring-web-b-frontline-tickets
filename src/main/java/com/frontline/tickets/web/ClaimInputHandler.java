package com.frontline.tickets.web;

import com.frontline.tickets.controller.ClaimController;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import tools.jackson.databind.DatabindException;

import java.util.Map;

@RestControllerAdvice(assignableTypes = ClaimController.class)
public class ClaimInputHandler {
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<GlobalExceptionHandler.ApiError> missing(
            MissingRequestHeaderException ex) {
        return invalid(ex.getHeaderName(), "Required");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<GlobalExceptionHandler.ApiError> malformed(
            MethodArgumentTypeMismatchException ex) {
        return invalid(ex.getName(), "Invalid identifier");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<GlobalExceptionHandler.ApiError> body(
            HttpMessageNotReadableException ex) {
        String field = "body";
        if (ex.getCause() instanceof DatabindException error && !error.getPath().isEmpty()) {
            String name = error.getPath().getFirst().getPropertyName();
            if (name != null) {
                field = name;
            }
        }
        return invalid(field, "Invalid JSON value");
    }

    private ResponseEntity<GlobalExceptionHandler.ApiError> invalid(String field, String detail) {
        return GlobalExceptionHandler.build(
                HttpStatus.BAD_REQUEST, "Invalid request", Map.of(field, detail));
    }
}
