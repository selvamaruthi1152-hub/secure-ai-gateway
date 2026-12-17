package com.securegateway.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.securegateway.GatewayRequest;
import com.securegateway.pii.PiiDetectionService;
import com.securegateway.pii.PiiRedactionService;

class GatewayServiceTest {

    private GatewayService createGatewayService(
            AtomicReference<GatewayRequest> providerReceived) {

        PiiDetectionService detectionService =
                new PiiDetectionService();

        PiiRedactionService redactionService =
                new PiiRedactionService(detectionService);

        return new GatewayService(
                redactionService,
                request -> {
                    providerReceived.set(request);
                    return null;
                }
        );
    }

    @Test
    void shouldRedactAllSupportedPiiBeforeProviderCall() {

        AtomicReference<GatewayRequest> providerReceived =
                new AtomicReference<>();

        GatewayService gatewayService =
                createGatewayService(providerReceived);

        String originalMessage =
                "Email selva@example.com, "
                + "phone 9876543210, "
                + "card 4111 1111 1111 1111, "
                + "Aadhaar 1234 5678 9012.";

        GatewayRequest originalRequest = new GatewayRequest(
                "demo-model",
                List.of(
                        new GatewayRequest.Message("user", originalMessage)
                ),
                100
        );

        gatewayService.processRequest(originalRequest);

        GatewayRequest received = providerReceived.get();

        assertNotNull(received);

        String providerMessage =
                received.messages().get(0).content();

        assertEquals(
                "Email [EMAIL_REDACTED], "
                + "phone [PHONE_REDACTED], "
                + "card [CARD_REDACTED], "
                + "Aadhaar [AADHAAR_REDACTED].",
                providerMessage
        );

        assertFalse(providerMessage.contains("selva@example.com"));
        assertFalse(providerMessage.contains("9876543210"));
        assertFalse(providerMessage.contains("4111 1111 1111 1111"));
        assertFalse(providerMessage.contains("1234 5678 9012"));

        assertEquals(
                originalMessage,
                originalRequest.messages().get(0).content()
        );
    }

    @Test
    void shouldRedactPiiAcrossMultipleMessages() {

        AtomicReference<GatewayRequest> providerReceived =
                new AtomicReference<>();

        GatewayService gatewayService =
                createGatewayService(providerReceived);

        GatewayRequest originalRequest = new GatewayRequest(
                "demo-model",
                List.of(
                        new GatewayRequest.Message(
                                "system",
                                "Protect user information."
                        ),
                        new GatewayRequest.Message(
                                "user",
                                "My email is user@example.com."
                        ),
                        new GatewayRequest.Message(
                                "assistant",
                                "Contact number: +12025550147"
                        )
                ),
                100
        );

        gatewayService.processRequest(originalRequest);

        GatewayRequest received = providerReceived.get();

        assertNotNull(received);
        assertEquals(3, received.messages().size());

        assertEquals(
                "Protect user information.",
                received.messages().get(0).content()
        );

        assertEquals(
                "My email is [EMAIL_REDACTED].",
                received.messages().get(1).content()
        );

        assertEquals(
                "Contact number: [PHONE_REDACTED]",
                received.messages().get(2).content()
        );

        // Verify original messages were not modified.
        assertEquals(
                "My email is user@example.com.",
                originalRequest.messages().get(1).content()
        );

        assertEquals(
                "Contact number: +12025550147",
                originalRequest.messages().get(2).content()
        );
    }

    @Test
    void shouldUseDefaultMaxTokensWhenClientOmitsIt() {

        AtomicReference<GatewayRequest> providerReceived =
                new AtomicReference<>();

        GatewayService gatewayService =
                createGatewayService(providerReceived);

        GatewayRequest request = new GatewayRequest(
                "demo-model",
                List.of(
                        new GatewayRequest.Message(
                                "user",
                                "Explain how an API gateway works."
                        )
                ),
                null
        );

        gatewayService.processRequest(request);

        assertNotNull(providerReceived.get());
        assertEquals(
                GatewayRequest.DEFAULT_MAX_TOKENS,
                providerReceived.get().maxTokensOrDefault()
        );
    }

    @Test
    void shouldPreserveNormalTextWithoutModification() {

        AtomicReference<GatewayRequest> providerReceived =
                new AtomicReference<>();

        GatewayService gatewayService =
                createGatewayService(providerReceived);

        String normalMessage =
                "Explain how an API gateway manages incoming requests.";

        GatewayRequest request = new GatewayRequest(
                "demo-model",
                List.of(
                        new GatewayRequest.Message("user", normalMessage)
                ),
                100
        );

        gatewayService.processRequest(request);

        assertNotNull(providerReceived.get());

        assertEquals(
                normalMessage,
                providerReceived.get().messages().get(0).content()
        );
    }
}
