package com.securegateway.security;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private final ApiKeyAuthenticationService authenticationService;

    public ApiKeyAuthenticationFilter(
            ApiKeyAuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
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

        String authorization =
                request.getHeader(HttpHeaders.AUTHORIZATION);

        if (authorization == null
                || authorization.length() < 7
                || !authorization.regionMatches(
                        true, 0, "Bearer ", 0, 7)) {
            reject(response);
            return;
        }

        String rawKey = authorization.substring(7).trim();

        Optional<TenantPrincipal> principal;

        try {
            principal = authenticationService.authenticate(rawKey);
        } catch (ApiKeyAuthenticationService.TenantInactiveException exception) {
            request.setAttribute("gateway.rejection_reason", "TENANT_INACTIVE");
            rejectForbidden(response);
            return;
        }

        if (principal.isEmpty()) {
            reject(response);
            return;
        }

        TenantPrincipal tenantPrincipal = principal.get();

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        tenantPrincipal,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_TENANT"))
                );

        SecurityContextHolder.getContext()
                .setAuthentication(authentication);

        TenantContext.setTenantId(tenantPrincipal.getTenantId());

        // Safe metadata only; never store the API key.
        request.setAttribute(
                "gateway.tenant_id",
                tenantPrincipal.getTenantId()
        );

        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }

    private void reject(HttpServletResponse response)
            throws IOException {

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write(
                "{\"error\":\"Unauthorized\",\"message\":\"Invalid or missing API key\"}"
        );
    }

    private void rejectForbidden(HttpServletResponse response)
            throws IOException {

        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.getWriter().write(
                "{\"error\":\"tenant_inactive\",\"message\":\"Tenant is not active\"}"
        );
    }
}
