package com.securegateway.pii;

import java.util.List;

import org.springframework.stereotype.Service;

import com.securegateway.pii.PiiDetectionService.DetectedPii;
import com.securegateway.pii.PiiDetectionService.PiiType;

@Service
public class PiiRedactionService {

    private final PiiDetectionService detectionService;

    public PiiRedactionService(PiiDetectionService detectionService) {
        this.detectionService = detectionService;
    }

    public String redact(String text) {
        return redactWithCount(text).text();
    }

    public RedactionResult redactWithCount(String text) {

        if (text == null || text.isBlank()) {
            return new RedactionResult(text, 0);
        }

        List<DetectedPii> detected = detectionService.detect(text);

        StringBuilder sanitized = new StringBuilder(text);

        for (int i = detected.size() - 1; i >= 0; i--) {
            DetectedPii pii = detected.get(i);

            sanitized.replace(
                    pii.start(),
                    pii.end(),
                    getReplacement(pii.type())
            );
        }

        return new RedactionResult(sanitized.toString(), detected.size());
    }

    private String getReplacement(PiiType type) {
        return switch (type) {
            case EMAIL -> "[EMAIL_REDACTED]";
            case PHONE -> "[PHONE_REDACTED]";
            case CARD -> "[CARD_REDACTED]";
            case AADHAAR -> "[AADHAAR_REDACTED]";
        };
    }

    public record RedactionResult(String text, int count) {}
}
