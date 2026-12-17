package com.securegateway.exception;

import java.time.Instant;
import java.util.List;

import com.securegateway.provider.AiProviderException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger logger =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidationErrors(
            MethodArgumentNotValidException exception) {

        List<ValidationDetail> details =
                exception.getBindingResult()
                        .getFieldErrors()
                        .stream()
                        .map(this::toValidationDetail)
                        .toList();

        ApiError error = new ApiError(
                "validation_failed",
                "Request validation failed",
                Instant.now(),
                details
        );

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(error);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleInvalidJson(
            HttpMessageNotReadableException exception) {

        ApiError error = new ApiError(
                "invalid_request_body",
                "Request body is invalid or malformed",
                Instant.now(),
                List.of()
        );

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(error);
    }

    @ExceptionHandler(AiProviderException.class)
    public ResponseEntity<ApiError> handleProviderError(
            AiProviderException exception) {

        HttpStatus status;
        String errorCode;
        String message;

        switch (exception.getReason()) {

            case UNAVAILABLE -> {
                status = HttpStatus.SERVICE_UNAVAILABLE;
                errorCode = "provider_unavailable";
                message = "AI provider is currently unavailable";
            }

            case TIMEOUT -> {
                status = HttpStatus.GATEWAY_TIMEOUT;
                errorCode = "provider_timeout";
                message = "AI provider request timed out";
            }

            case BAD_RESPONSE -> {
                status = HttpStatus.BAD_GATEWAY;
                errorCode = "provider_error";
                message = "AI provider returned an invalid response";
            }

            default -> {
                status = HttpStatus.BAD_GATEWAY;
                errorCode = "provider_error";
                message = "AI provider request failed";
            }
        }

        ApiError error = new ApiError(
                errorCode,
                message,
                Instant.now(),
                List.of()
        );

        return ResponseEntity
                .status(status)
                .body(error);
    }


    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArgument(
            IllegalArgumentException exception) {

        ApiError error = new ApiError(
                "invalid_request",
                exception.getMessage() == null
                        ? "Invalid request"
                        : exception.getMessage(),
                Instant.now(),
                List.of()
        );

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(error);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleConflict(
            DataIntegrityViolationException exception) {

        ApiError error = new ApiError(
                "conflict",
                "The resource conflicts with an existing record",
                Instant.now(),
                List.of()
        );

        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(error);
    }

    @ExceptionHandler({
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class
    })
    public ResponseEntity<ApiError> handleInvalidParameter(Exception exception) {

        ApiError error = new ApiError(
                "invalid_request",
                "Invalid or missing request parameter",
                Instant.now(),
                List.of()
        );

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(error);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(
            NoResourceFoundException exception) {

        ApiError error = new ApiError(
                "not_found",
                "The requested endpoint was not found",
                Instant.now(),
                List.of()
        );

        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(error);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException exception) {

        ApiError error = new ApiError(
                "method_not_allowed",
                "HTTP method is not supported for this endpoint",
                Instant.now(),
                List.of()
        );

        return ResponseEntity
                .status(HttpStatus.METHOD_NOT_ALLOWED)
                .headers(headers -> {
                    if (exception.getSupportedHttpMethods() != null) {
                        headers.setAllow(exception.getSupportedHttpMethods());
                    }
                })
                .body(error);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpectedError(
            Exception exception) {

        logger.error("Unhandled request error", exception);

        ApiError error = new ApiError(
                "internal_server_error",
                "An unexpected error occurred while processing the request",
                Instant.now(),
                List.of()
        );

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(error);
    }

    private ValidationDetail toValidationDetail(FieldError error) {

        return new ValidationDetail(
                error.getField(),
                error.getDefaultMessage() != null
                        ? error.getDefaultMessage()
                        : "Invalid value"
        );
    }

    public record ApiError(
            String error,
            String message,
            Instant timestamp,
            List<ValidationDetail> details
    ) {}

    public record ValidationDetail(
            String field,
            String reason
    ) {}
}
