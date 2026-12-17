package com.securegateway;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Accept the extra fields used by OpenAI-compatible clients (temperature,
// top_p, stream, ...) without rejecting the whole request.
@JsonIgnoreProperties(ignoreUnknown = true)
public record GatewayRequest(

    @NotBlank(message = "Model is required")
    @Size(max = 100, message = "Model name cannot exceed 100 characters")
    String model,

    @NotEmpty(message = "At least one message is required")
    @Size(max = 100, message = "Maximum 100 messages are allowed")
    List<@Valid Message> messages,

    @Min(value = 1, message = "max_tokens must be at least 1")
    @Max(value = 8192, message = "max_tokens cannot exceed 8192")
    @JsonProperty("max_tokens")
    Integer maxTokens

) {

    // OpenAI-compatible clients may omit max_tokens; use this default.
    public static final int DEFAULT_MAX_TOKENS = 1024;

    public int maxTokensOrDefault() {
        return maxTokens == null ? DEFAULT_MAX_TOKENS : maxTokens;
    }

    public record Message(

        @NotBlank(message = "Message role is required")
        @Size(max = 20, message = "Role cannot exceed 20 characters")
        @Pattern(
            regexp = "^(system|user|assistant)$",
            message = "Role must be system, user, or assistant"
        )
        String role,

        @NotBlank(message = "Message content cannot be empty")
        @Size(max = 32000, message = "Message content cannot exceed 32000 characters")
        String content

    ) {}
}
