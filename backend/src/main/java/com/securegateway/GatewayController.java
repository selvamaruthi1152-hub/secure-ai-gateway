package com.securegateway;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.securegateway.provider.GatewayResponse;
import com.securegateway.service.GatewayService;

@RestController
@RequestMapping
public class GatewayController {

    private final GatewayService gatewayService;

    public GatewayController(GatewayService gatewayService) {
        this.gatewayService = gatewayService;
    }

    @GetMapping("/")
    public Map<String, String> root() {
        return Map.of(
                "project", "Secure AI Gateway",
                "status", "running",
                "language", "Java",
                "framework", "Spring Boot"
        );
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of(
                "status", "healthy",
                "service", "java-gateway"
        );
    }

    @PostMapping("/v1/chat/completions")
    public ResponseEntity<GatewayResponse> chatCompletions(
            @Valid @RequestBody GatewayRequest request,
            HttpServletRequest servletRequest) {

        servletRequest.setAttribute("gateway.model", request.model());

        GatewayResponse response = gatewayService.processRequest(
                request,
                count -> servletRequest.setAttribute(
                        "gateway.pii_redactions",
                        count
                )
        );

        return ResponseEntity.ok(response);
    }
}
