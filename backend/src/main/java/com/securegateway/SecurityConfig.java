package com.securegateway;

import jakarta.servlet.DispatcherType;

import com.securegateway.audit.RequestAuditService;
import com.securegateway.concurrency.ConcurrencyLimitFilter;
import com.securegateway.concurrency.ConcurrencyLimitService;
import com.securegateway.ratelimit.RateLimitFilter;
import com.securegateway.ratelimit.RateLimitService;
import com.securegateway.security.AdminAuthenticationFilter;
import com.securegateway.security.ApiKeyAuthenticationFilter;
import com.securegateway.security.ApiKeyAuthenticationService;
import com.securegateway.tenant.TenantRepository;

import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ApiKeyAuthenticationService authenticationService,
            RateLimitService rateLimitService,
            ConcurrencyLimitService concurrencyLimitService,
            TenantRepository tenantRepository,
            MeterRegistry meterRegistry,
            RequestAuditService requestAuditService,
            @Value("${GATEWAY_ADMIN_KEY:}") String adminSecret,
            @Value("${gateway.provider:mock}") String provider)
            throws Exception {

        GatewayRequestContextFilter requestContextFilter =
                new GatewayRequestContextFilter(
                        requestAuditService,
                        provider
                );

        AdminAuthenticationFilter adminFilter =
                new AdminAuthenticationFilter(adminSecret);

        ApiKeyAuthenticationFilter apiKeyFilter =
                new ApiKeyAuthenticationFilter(authenticationService);

        RateLimitFilter rateLimitFilter =
                new RateLimitFilter(
                        rateLimitService,
                        tenantRepository,
                        meterRegistry
                );

        ConcurrencyLimitFilter concurrencyFilter =
                new ConcurrencyLimitFilter(concurrencyLimitService);

        http
            .csrf(AbstractHttpConfigurer::disable)

            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )

            .authorizeHttpRequests(auth -> auth

                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()

                .requestMatchers(
                    "/",
                    "/health",
                    "/error",
                    "/actuator/health",
                    "/actuator/prometheus"
                ).permitAll()

                .requestMatchers(
                    "/api/v1/tenants",
                    "/api/v1/tenants/**",
                    "/api/v1/monitoring",
                    "/api/v1/monitoring/**"
                ).hasRole("ADMIN")

                .requestMatchers("/v1/**").hasRole("TENANT")

                .anyRequest().denyAll()
            )

            // Audit filter wraps the security filters so it sees their responses.
            .addFilterBefore(
                requestContextFilter,
                SecurityContextHolderFilter.class
            )

            .addFilterAfter(
                adminFilter,
                SecurityContextHolderFilter.class
            )

            .addFilterAfter(
                apiKeyFilter,
                AdminAuthenticationFilter.class
            )

            .addFilterAfter(
                rateLimitFilter,
                ApiKeyAuthenticationFilter.class
            )

            .addFilterAfter(
                concurrencyFilter,
                RateLimitFilter.class
            );

        return http.build();
    }
}
