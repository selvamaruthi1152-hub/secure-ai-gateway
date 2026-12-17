package com.securegateway.provider;

import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.securegateway.GatewayRequest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
@ConditionalOnProperty(
        name = "gateway.provider",
        havingValue = "ollama"
)
public class OllamaAiProviderClient implements AiProviderClient {

    private final RestClient restClient;
    private final String model;

    public OllamaAiProviderClient(
            @Value("${gateway.ollama.base-url}") String baseUrl,
            @Value("${gateway.ollama.model}") String model,
            @Value("${gateway.ollama.connect-timeout-seconds:5}")
            int connectTimeoutSeconds,
            @Value("${gateway.ollama.request-timeout-seconds:240}")
            int requestTimeoutSeconds) {

        if (connectTimeoutSeconds <= 0 || requestTimeoutSeconds <= 0) {
            throw new IllegalArgumentException(
                    "Provider timeout values must be positive"
            );
        }

        this.model = model;

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(connectTimeoutSeconds))
                .build();

        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(httpClient);

        requestFactory.setReadTimeout(
                Duration.ofSeconds(requestTimeoutSeconds)
        );

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public GatewayResponse complete(GatewayRequest request) {

        List<Map<String, String>> messages =
                request.messages().stream()
                        .map(message -> Map.of(
                                "role", message.role(),
                                "content", message.content()
                        ))
                        .toList();

        Map<String, Object> payload = Map.of(
                "model", model,
                "messages", messages,
                "stream", false,
                "options", Map.of(
                        "num_predict", request.maxTokensOrDefault()
                )
        );

        JsonNode response;

        try {

            response = restClient.post()
                    .uri("/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);

        } catch (ResourceAccessException exception) {

            if (isTimeout(exception)) {

                throw new AiProviderException(
                        AiProviderException.Reason.TIMEOUT,
                        "AI provider request timed out",
                        exception
                );
            }

            throw new AiProviderException(
                    AiProviderException.Reason.UNAVAILABLE,
                    "AI provider is unavailable",
                    exception
            );

        } catch (RestClientResponseException exception) {

            throw new AiProviderException(
                    AiProviderException.Reason.BAD_RESPONSE,
                    "AI provider returned an error",
                    exception
            );

        } catch (RestClientException exception) {

            throw new AiProviderException(
                    AiProviderException.Reason.BAD_RESPONSE,
                    "AI provider communication failed",
                    exception
            );
        }

        if (response == null
                || !response.hasNonNull("message")
                || !response.path("message").hasNonNull("content")) {

            throw new AiProviderException(
                    AiProviderException.Reason.BAD_RESPONSE,
                    "AI provider returned an invalid response",
                    null
            );
        }

        String content =
                response.path("message").path("content").asText();

        return new GatewayResponse(
                "chatcmpl-" + UUID.randomUUID(),
                "chat.completion",
                Instant.now().getEpochSecond(),
                this.model,
                List.of(
                        new GatewayResponse.Choice(
                                0,
                                new GatewayResponse.Message(
                                        "assistant",
                                        content
                                ),
                                "stop"
                        )
                )
        );
    }

    private boolean isTimeout(Throwable exception) {

        Throwable current = exception;

        while (current != null) {

            if (current instanceof HttpTimeoutException
                    || current.getClass().getSimpleName()
                            .toLowerCase()
                            .contains("timeout")) {

                return true;
            }

            current = current.getCause();
        }

        return false;
    }
}
