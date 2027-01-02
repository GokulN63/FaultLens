package com.faultlensAI.faultlens.exception;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;

import org.springframework.validation.FieldError;

import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;

import org.springframework.web.servlet.mvc.method.annotation
        .ResponseEntityExceptionHandler;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler
        extends ResponseEntityExceptionHandler {

    private static final Logger log =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // Handle standard Spring MVC exceptions.
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex,
            Object body,
            HttpHeaders headers,
            HttpStatusCode statusCode,
            WebRequest request) {

        Map<String, String> fieldErrors = new LinkedHashMap<>();

        String message;

        // Handle request field validation errors.
        if (ex instanceof MethodArgumentNotValidException validationException) {

            for (FieldError fieldError :
                    validationException.getBindingResult().getFieldErrors()) {

                String fieldName = fieldError.getField();

                String errorMessage = fieldError.getDefaultMessage();

                fieldErrors.putIfAbsent(
                        fieldName,
                        errorMessage != null
                                ? errorMessage
                                : "Invalid value"
                );
            }

            message = "Request validation failed";

        } else if (ex instanceof HttpMessageNotReadableException) {

            // Handle malformed JSON, empty bodies and invalid data types.
            message = "Invalid or missing JSON request body";

        } else {

            // Handle other standard HTTP errors.
            message = getSafeMessage(statusCode.value());
        }

        if (statusCode.is5xxServerError()) {
            log.error(
                    "Server error. Status={}, exception={}",
                    statusCode.value(),
                    ex.getClass().getSimpleName()
            );
        }

        ApiError apiError = buildApiError(
                statusCode,
                message,
                request,
                fieldErrors
        );

        return super.handleExceptionInternal(
                ex,
                apiError,
                headers,
                statusCode,
                request
        );
    }

    // Handle unexpected application errors.
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpectedException(
            Exception ex,
            WebRequest request) {

        log.error(
                "Unexpected application error. Exception={}",
                ex.getClass().getSimpleName()
        );

        ApiError apiError = buildApiError(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected server error occurred",
                request,
                Map.of()
        );

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(apiError);
    }

    // Build a consistent API error response.
    private ApiError buildApiError(
            HttpStatusCode statusCode,
            String message,
            WebRequest request,
            Map<String, String> fieldErrors) {

        HttpStatus status = HttpStatus.resolve(statusCode.value());

        String error = status != null
                ? status.getReasonPhrase()
                : "HTTP Error";

        String path = request instanceof ServletWebRequest servletRequest
                ? servletRequest.getRequest().getRequestURI()
                : "";

        return new ApiError(
                statusCode.value(),
                error,
                message,
                path,
                fieldErrors
        );
    }

    // Return safe messages without exposing internal exception details.
    private String getSafeMessage(int statusCode) {

        return switch (statusCode) {

            case 400 -> "Invalid request";
            case 404 -> "Requested resource was not found";
            case 405 -> "HTTP method is not allowed for this endpoint";
            case 406 -> "Requested response format is not supported";
            case 415 -> "Unsupported request content type";
            case 500 -> "An unexpected server error occurred";
            default -> "Request could not be processed";
        };
    }

    @ExceptionHandler(InvalidIncidentIdException.class)
    public ResponseEntity<ApiError> handleInvalidIncidentId(
            InvalidIncidentIdException ex, HttpServletRequest request) {
        return ResponseEntity.badRequest().body(new ApiError(
                400, "Bad Request", ex.getMessage(), request.getRequestURI(), Map.of()));
    }

    @ExceptionHandler(IncidentNotFoundException.class)
    public ResponseEntity<ApiError> handleIncidentNotFound(
            IncidentNotFoundException ex, HttpServletRequest request) {
        return ResponseEntity.status(404).body(new ApiError(
                404, "Not Found", ex.getMessage(), request.getRequestURI(), Map.of()));
    }
}
