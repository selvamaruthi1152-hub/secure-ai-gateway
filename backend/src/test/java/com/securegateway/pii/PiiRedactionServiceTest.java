package com.securegateway.pii;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PiiRedactionServiceTest {

    private final PiiRedactionService redactionService =
            new PiiRedactionService(new PiiDetectionService());

    @Test
    void shouldRedactEmail() {
        String result = redactionService.redact(
                "Contact me at selva@example.com"
        );

        assertEquals("Contact me at [EMAIL_REDACTED]", result);
    }

    @Test
    void shouldRedactIndianPhoneNumber() {
        String result = redactionService.redact(
                "My phone number is 9876543210"
        );

        assertEquals("My phone number is [PHONE_REDACTED]", result);
    }

    @Test
    void shouldRedactInternationalPhoneNumber() {
        String result = redactionService.redact(
                "International number: +12025550123"
        );

        assertEquals(
                "International number: [PHONE_REDACTED]",
                result
        );
    }

    @Test
    void shouldRedactValidCreditCardNumber() {
        String result = redactionService.redact(
                "Test card: 4111 1111 1111 1111"
        );

        assertEquals("Test card: [CARD_REDACTED]", result);
    }

    @Test
    void shouldNotRedactInvalidCreditCardNumber() {
        String result = redactionService.redact(
                "Invalid test card: 4111111111111112"
        );

        assertEquals("Invalid test card: 4111111111111112", result);
    }

    @Test
    void shouldRedactAadhaarLikeNumber() {
        String result = redactionService.redact(
                "Aadhaar-like number: 1234 5678 9012"
        );

        assertEquals(
                "Aadhaar-like number: [AADHAAR_REDACTED]",
                result
        );
    }

    @Test
    void shouldRedactMultiplePiiTypesTogether() {
        String result = redactionService.redact(
                "Email: selva@example.com, " +
                "Phone: 9876543210, " +
                "Card: 4111111111111111, " +
                "Aadhaar: 123456789012"
        );

        assertEquals(
                "Email: [EMAIL_REDACTED], " +
                "Phone: [PHONE_REDACTED], " +
                "Card: [CARD_REDACTED], " +
                "Aadhaar: [AADHAAR_REDACTED]",
                result
        );
    }

    @Test
    void shouldNotConsumeTheSeparatorAfterACardNumber() {
        String result = redactionService.redact(
                "card 4111 1111 1111 1111 next"
        );

        assertEquals("card [CARD_REDACTED] next", result);
    }

    @Test
    void shouldMergeOverlappingPiiSoNoDigitsLeak() {
        String result = redactionService.redact(
                " +756828081414129 1736"
        );

        assertEquals(" [CARD_REDACTED]", result);
        assertFalse(result.matches(".*\\d.*"));
    }

    @Test
    void shouldPreserveNormalText() {
        String message =
                "Hello, I am testing my application. Order number 12345.";

        assertEquals(message, redactionService.redact(message));
    }

    @Test
    void shouldHandleEmptyInput() {
        assertEquals("", redactionService.redact(""));
    }

    @Test
    void shouldHandleBlankInput() {
        assertEquals("   ", redactionService.redact("   "));
    }

    @Test
    void shouldHandleNullInput() {
        assertNull(redactionService.redact(null));
    }
}
