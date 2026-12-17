package com.securegateway.service;

import java.util.List;
import java.util.function.IntConsumer;

import org.springframework.stereotype.Service;

import com.securegateway.GatewayRequest;
import com.securegateway.pii.PiiRedactionService;
import com.securegateway.pii.PiiRedactionService.RedactionResult;
import com.securegateway.provider.AiProviderClient;
import com.securegateway.provider.GatewayResponse;

@Service
public class GatewayService {

    private final PiiRedactionService piiRedactionService;
    private final AiProviderClient aiProviderClient;

    public GatewayService(
            PiiRedactionService piiRedactionService,
            AiProviderClient aiProviderClient) {

        this.piiRedactionService = piiRedactionService;
        this.aiProviderClient = aiProviderClient;
    }

    public GatewayResponse processRequest(GatewayRequest request) {
        return processRequest(request, ignored -> {});
    }

    public GatewayResponse processRequest(
            GatewayRequest request,
            IntConsumer redactionCountConsumer) {

        int totalRedactions = 0;

        List<GatewayRequest.Message> sanitizedMessages =
                new java.util.ArrayList<>();

        for (GatewayRequest.Message message : request.messages()) {

            RedactionResult result =
                    piiRedactionService.redactWithCount(message.content());

            totalRedactions += result.count();

            sanitizedMessages.add(
                    new GatewayRequest.Message(
                            message.role(),
                            result.text()
                    )
            );
        }

        redactionCountConsumer.accept(totalRedactions);

        GatewayRequest sanitizedRequest = new GatewayRequest(
                request.model(),
                sanitizedMessages,
                request.maxTokensOrDefault()
        );

        return aiProviderClient.complete(sanitizedRequest);
    }
}
