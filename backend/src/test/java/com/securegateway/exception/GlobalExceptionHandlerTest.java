package com.securegateway.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.securegateway.exception.GlobalExceptionHandler.ApiError;
import com.securegateway.provider.AiProviderException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler =
            new GlobalExceptionHandler();

    @Test
    void shouldReturn503WhenProviderIsUnavailable() {

        AiProviderException exception = new AiProviderException(
                AiProviderException.Reason.UNAVAILABLE,
                "Internal connection failure",
                null
        );

        ResponseEntity<ApiError> response =
                handler.handleProviderError(exception);

        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                response.getStatusCode()
        );

        assertEquals(
                "provider_unavailable",
                response.getBody().error()
        );

        assertEquals(
                "AI provider is currently unavailable",
                response.getBody().message()
        );
    }

    @Test
    void shouldReturn504WhenProviderTimesOut() {

        AiProviderException exception = new AiProviderException(
                AiProviderException.Reason.TIMEOUT,
                "Internal timeout details",
                null
        );

        ResponseEntity<ApiError> response =
                handler.handleProviderError(exception);

        assertEquals(
                HttpStatus.GATEWAY_TIMEOUT,
                response.getStatusCode()
        );

        assertEquals(
                "provider_timeout",
                response.getBody().error()
        );

        assertEquals(
                "AI provider request timed out",
                response.getBody().message()
        );
    }

    @Test
    void shouldReturn502WhenProviderReturnsInvalidResponse() {

        AiProviderException exception = new AiProviderException(
                AiProviderException.Reason.BAD_RESPONSE,
                "Internal provider response details",
                null
        );

        ResponseEntity<ApiError> response =
                handler.handleProviderError(exception);

        assertEquals(
                HttpStatus.BAD_GATEWAY,
                response.getStatusCode()
        );

        assertEquals(
                "provider_error",
                response.getBody().error()
        );

        assertEquals(
                "AI provider returned an invalid response",
                response.getBody().message()
        );
    }

    @Test
    void shouldNotExposeInternalProviderErrorDetails() {

        AiProviderException exception = new AiProviderException(
                AiProviderException.Reason.UNAVAILABLE,
                "Sensitive internal connection information",
                null
        );

        ResponseEntity<ApiError> response =
                handler.handleProviderError(exception);

        assertFalse(
                response.getBody().message()
                        .contains("Sensitive internal connection information")
        );
    }
}
