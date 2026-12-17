package com.securegateway.ratelimit;

import java.io.IOException;
import java.util.Optional;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.web.filter.OncePerRequestFilter;

import com.securegateway.security.TenantContext;
import com.securegateway.tenant.Tenant;
import com.securegateway.tenant.TenantRepository;

public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;
    private final TenantRepository tenantRepository;
    private final MeterRegistry meterRegistry;

    public RateLimitFilter(
            RateLimitService rateLimitService,
            TenantRepository tenantRepository,
            MeterRegistry meterRegistry) {

        this.rateLimitService = rateLimitService;
        this.tenantRepository = tenantRepository;
        this.meterRegistry = meterRegistry;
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
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(
                    "{\"error\":\"unauthorized\","
                    + "\"message\":\"Tenant authentication required\"}"
            );
            return;
        }

        RateLimitService.Decision decision;

        try {
            Optional<Tenant> tenant =
                    tenantRepository.findActiveByTenantId(tenantId.get());

            if (tenant.isEmpty()) {
                request.setAttribute("gateway.rejection_reason", "TENANT_INACTIVE");
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType("application/json");
                response.setCharacterEncoding("UTF-8");
                response.getWriter().write(
                        "{\"error\":\"tenant_inactive\","
                        + "\"message\":\"Tenant is not active\"}"
                );
                return;
            }

            decision = rateLimitService.check(
                    tenantId.get(),
                    tenant.get().getRateLimitRps(),
                    tenant.get().getRateLimitWindowSeconds()
            );

        } catch (Exception exception) {

            response.setStatus(
                    HttpServletResponse.SC_SERVICE_UNAVAILABLE
            );

            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");

            response.getWriter().write(
                    "{\"error\":\"rate_limiter_unavailable\","
                    + "\"message\":\"Request processing is temporarily unavailable.\"}"
            );
            return;
        }

        response.setHeader(
                "X-RateLimit-Limit",
                String.valueOf(decision.limit())
        );

        response.setHeader(
                "X-RateLimit-Remaining",
                String.valueOf(decision.remaining())
        );

        response.setHeader(
                "X-RateLimit-Window",
                String.valueOf(decision.windowSeconds())
        );

        response.setHeader(
                "X-RateLimit-Short-Limit",
                String.valueOf(decision.shortLimit())
        );

        response.setHeader(
                "X-RateLimit-Short-Remaining",
                String.valueOf(decision.shortRemaining())
        );

        response.setHeader(
                "X-RateLimit-Short-Window",
                "1"
        );

        if (!decision.allowed()) {

            request.setAttribute(
                    "gateway.rejection_reason",
                    "RATE_LIMITED"
            );

            String exceededWindow =
                    "short".equals(decision.exceededWindow())
                            ? "short"
                            : "long".equals(decision.exceededWindow())
                                    ? "long"
                                    : "unknown";

            meterRegistry.counter(
                    "gateway.rate.limit.rejected",
                    "window",
                    exceededWindow
            ).increment();

            long retryAfter = Math.max(
                    1,
                    (decision.retryAfterMillis() + 999) / 1000
            );

            response.setStatus(
                    429
            );

            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");

            response.setHeader(
                    "Retry-After",
                    String.valueOf(retryAfter)
            );

            response.setHeader(
                    "X-RateLimit-Exceeded-Window",
                    decision.exceededWindow()
            );

            response.getWriter().write(
                    "{\"error\":\"rate_limit_exceeded\","
                    + "\"message\":\"Too many requests. Please try again later.\"}"
            );
            return;
        }

        meterRegistry.counter(
                "gateway.rate.limit.allowed"
        ).increment();

        filterChain.doFilter(request, response);
    }
}
