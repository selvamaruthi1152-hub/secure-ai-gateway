package com.securegateway.concurrency;

import java.io.IOException;
import java.util.Optional;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import com.securegateway.security.TenantContext;

import com.securegateway.concurrency.ConcurrencyLimitService.AcquireResult;
import com.securegateway.concurrency.ConcurrencyLimitService.Status;

public class ConcurrencyLimitFilter extends OncePerRequestFilter {

    private static final Logger logger =
            LoggerFactory.getLogger(ConcurrencyLimitFilter.class);

    private final ConcurrencyLimitService concurrencyLimitService;

    public ConcurrencyLimitFilter(
            ConcurrencyLimitService concurrencyLimitService) {
        this.concurrencyLimitService = concurrencyLimitService;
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

        Optional<String> tenantId = TenantContext.getTenantId();

        if (tenantId.isEmpty()) {
            response.sendError(
                    HttpServletResponse.SC_UNAUTHORIZED,
                    "Tenant authentication required"
            );
            return;
        }

        String currentTenant = tenantId.get();

        AcquireResult result;

        try {
            result = concurrencyLimitService.tryAcquire(currentTenant);
        } catch (Exception exception) {
            logger.error("Concurrency limiter unavailable", exception);

            writeError(
                    response,
                    HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "concurrency_limiter_unavailable",
                    "Request processing is temporarily unavailable."
            );
            return;
        }

        if (result.status() == Status.TENANT_LIMIT) {
            request.setAttribute(
                    "gateway.rejection_reason",
                    "TENANT_CONCURRENCY_LIMIT"
            );
            response.setHeader("Retry-After", "5");

            writeError(
                    response,
                    429,
                    "tenant_concurrency_limit",
                    "Your tenant has reached its simultaneous request limit."
            );
            return;
        }

        if (result.status() == Status.GLOBAL_LIMIT) {
            request.setAttribute(
                    "gateway.rejection_reason",
                    "GLOBAL_CONCURRENCY_LIMIT"
            );
            response.setHeader("Retry-After", "5");

            writeError(
                    response,
                    HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "gateway_capacity_reached",
                    "The gateway is currently handling its maximum capacity."
            );
            return;
        }

        String token = result.token();

        try {
            filterChain.doFilter(request, response);
        } finally {
            try {
                concurrencyLimitService.release(currentTenant, token);
            } catch (Exception exception) {
                logger.error(
                        "Failed to release concurrency slot for tenant",
                        exception
                );
            }
        }
    }

    private void writeError(
            HttpServletResponse response,
            int status,
            String error,
            String message) throws IOException {

        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        response.getWriter().write(
                "{\"error\":\"" + error + "\","
                + "\"message\":\"" + message + "\"}"
        );
    }
}
