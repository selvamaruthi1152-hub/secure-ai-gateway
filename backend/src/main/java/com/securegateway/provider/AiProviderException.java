package com.securegateway.provider;

public class AiProviderException extends RuntimeException {

    private final Reason reason;

    public AiProviderException(
            Reason reason,
            String message,
            Throwable cause) {

        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }

    public enum Reason {
        UNAVAILABLE,
        TIMEOUT,
        BAD_RESPONSE
    }
}
