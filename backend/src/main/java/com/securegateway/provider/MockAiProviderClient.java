package com.securegateway.provider;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.securegateway.GatewayRequest;

@Component
@ConditionalOnProperty(
        name = "gateway.provider",
        havingValue = "mock",
        matchIfMissing = true
)
public class MockAiProviderClient implements AiProviderClient {

    @Override
    public GatewayResponse complete(GatewayRequest request) {

        String response =
                "Mock AI Provider received your sanitized request. "
                + "Processed messages: "
                + request.messages().size()
                + ". This is a simulated AI response.";

        return new GatewayResponse(
                "chatcmpl-" + UUID.randomUUID(),
                "chat.completion",
                Instant.now().getEpochSecond(),
                request.model(),
                List.of(
                        new GatewayResponse.Choice(
                                0,
                                new GatewayResponse.Message(
                                        "assistant",
                                        response
                                ),
                                "stop"
                        )
                )
        );
    }
}
