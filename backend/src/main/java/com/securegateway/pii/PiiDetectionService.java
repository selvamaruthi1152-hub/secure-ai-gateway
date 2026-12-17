package com.securegateway.pii;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

@Service
public class PiiDetectionService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile(
                    "(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b"
            );

    private static final Pattern PHONE_PATTERN =
            Pattern.compile(
                    "(?<!\\d)(?:\\+91[-\\s]?|91[-\\s]?)?[6-9]\\d{9}(?!\\d)"
            );

    private static final Pattern INTERNATIONAL_PHONE_PATTERN =
            Pattern.compile(
                    "(?<!\\w)\\+[1-9]\\d{7,14}(?!\\d)"
            );

    // Final digit has no trailing separator, so redaction never eats the
    // space/hyphen that follows a card number.
    private static final Pattern CARD_PATTERN =
            Pattern.compile(
                    "(?<!\\d)(?:\\d[ -]?){12,18}\\d(?!\\d)"
            );

    private static final Pattern AADHAAR_PATTERN =
            Pattern.compile(
                    "(?<!\\d)\\d{4}[ -]?\\d{4}[ -]?\\d{4}(?!\\d)"
            );

    public List<DetectedPii> detect(String text) {

        List<DetectedPii> results = new ArrayList<>();

        if (text == null || text.isBlank()) {
            return results;
        }

        findMatches(text, EMAIL_PATTERN, PiiType.EMAIL, results);

        findMatches(text, PHONE_PATTERN, PiiType.PHONE, results);

        findMatches(
                text,
                INTERNATIONAL_PHONE_PATTERN,
                PiiType.PHONE,
                results
        );

        findCardMatches(text, results);

        findMatches(text, AADHAAR_PATTERN, PiiType.AADHAAR, results);

        return mergeOverlappingMatches(results);
    }

    private void findMatches(
            String text,
            Pattern pattern,
            PiiType type,
            List<DetectedPii> results
    ) {

        Matcher matcher = pattern.matcher(text);

        while (matcher.find()) {

            results.add(
                    new DetectedPii(
                            matcher.start(),
                            matcher.end(),
                            type
                    )
            );
        }
    }

    private void findCardMatches(
            String text,
            List<DetectedPii> results
    ) {

        Matcher matcher = CARD_PATTERN.matcher(text);

        while (matcher.find()) {

            String digits = matcher.group().replaceAll("\\D", "");

            if (digits.length() >= 13
                    && digits.length() <= 19
                    && passesLuhnCheck(digits)) {

                results.add(
                        new DetectedPii(
                                matcher.start(),
                                matcher.end(),
                                PiiType.CARD
                        )
                );
            }
        }
    }

    private boolean passesLuhnCheck(String number) {

        int sum = 0;
        boolean doubleDigit = false;

        for (int i = number.length() - 1; i >= 0; i--) {

            int digit = number.charAt(i) - '0';

            if (doubleDigit) {
                digit *= 2;

                if (digit > 9) {
                    digit -= 9;
                }
            }

            sum += digit;
            doubleDigit = !doubleDigit;
        }

        return sum % 10 == 0;
    }

    private List<DetectedPii> mergeOverlappingMatches(
            List<DetectedPii> matches
    ) {

        matches.sort((a, b) -> {

            int comparison = Integer.compare(a.start(), b.start());

            if (comparison != 0) {
                return comparison;
            }

            return Integer.compare(b.end(), a.end());
        });

        List<DetectedPii> filtered = new ArrayList<>();

        DetectedPii current = null;

        for (DetectedPii match : matches) {

            if (current == null) {
                current = match;
                continue;
            }

            if (match.start() < current.end()) {
                // Merge overlapping matches so no part of a longer value can
                // survive redaction. Prefer the type of the longer match.
                int currentLength = current.end() - current.start();
                int matchLength = match.end() - match.start();

                current = new DetectedPii(
                        current.start(),
                        Math.max(current.end(), match.end()),
                        matchLength > currentLength
                                ? match.type()
                                : current.type()
                );
            } else {
                filtered.add(current);
                current = match;
            }
        }

        if (current != null) {
            filtered.add(current);
        }

        return filtered;
    }

    public record DetectedPii(
            int start,
            int end,
            PiiType type
    ) {}

    public enum PiiType {
        EMAIL,
        PHONE,
        CARD,
        AADHAAR
    }
}
