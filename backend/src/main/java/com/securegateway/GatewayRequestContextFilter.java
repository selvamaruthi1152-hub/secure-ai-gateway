package com.securegateway;

import java.io.IOException;
import java.util.Locale;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import com.securegateway.audit.RequestAuditService;

public class GatewayRequestContextFilter extends OncePerRequestFilter {

    private static final Logger logger =
            LoggerFactory.getLogger(GatewayRequestContextFilter.class);

    private final RequestAuditService auditService;
    private final String provider;

    public GatewayRequestContextFilter(
            RequestAuditService auditService,
            String provider) {

        this.auditService = auditService;
        this.provider = provider;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getServletPath().startsWith("/v1/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String requestId = UUID.randomUUID().toString();
        long startTime = System.nanoTime();

        request.setAttribute("gateway.request_id", requestId);
        response.setHeader("X-Request-ID", requestId);

        // Keep the body buffered until the response time is known; otherwise
        // the final header is dropped once the response is committed.
        ContentCachingResponseWrapper wrappedResponse =
                new ContentCachingResponseWrapper(response);

        try {
            filterChain.doFilter(request, wrappedResponse);
        } finally {
            long durationMs =
                    (System.nanoTime() - startTime) / 1_000_000L;

            wrappedResponse.setHeader(
                    "X-Process-Time",
                    String.format(
                            Locale.ROOT,
                            "%.6f",
                            durationMs / 1000.0
                    )
            );

            try {
                Object tenant = request.getAttribute("gateway.tenant_id");
                Object model = request.getAttribute("gateway.model");
                Object redactions =
                        request.getAttribute("gateway.pii_redactions");
                Object rejection =
                        request.getAttribute("gateway.rejection_reason");

                int redactionCount =
                        redactions instanceof Integer count ? count : 0;

                String outcome;

                if (rejection instanceof String reason) {
                    outcome = reason;
                } else if (wrappedResponse.getStatus() >= 200
                        && wrappedResponse.getStatus() < 300) {
                    outcome = "SUCCESS";
                } else if (wrappedResponse.getStatus() >= 500) {
                    outcome = "SERVER_ERROR";
                } else {
                    outcome = "CLIENT_ERROR";
                }

                String endpoint = request.getServletPath();

                if (endpoint.length() > 255) {
                    endpoint = endpoint.substring(0, 255);
                }

                String modelName = model instanceof String value
                        ? value
                        : null;

                auditService.record(
                        requestId,
                        tenant instanceof String value ? value : null,
                        request.getMethod(),
                        endpoint,
                        wrappedResponse.getStatus(),
                        durationMs,
                        provider,
                        modelName,
                        redactionCount,
                        outcome
                );

            } catch (Exception exception) {
                // Audit failure must never replace the original API response.
                logger.error("Could not save gateway request audit event", exception);
            } finally {
                // Write the buffered body after the timing header is in place.
                wrappedResponse.copyBodyToResponse();
            }
        }
    }
}
