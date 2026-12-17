package com.securegateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.securegateway.audit.RequestAuditService;

class GatewayRequestContextFilterTest {

    @Test
    void shouldAddProcessTimeHeaderWithoutLosingTheResponseBody()
            throws Exception {

        RequestAuditService auditService = mock(RequestAuditService.class);
        GatewayRequestContextFilter filter =
                new GatewayRequestContextFilter(auditService, "mock");

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setServletPath("/v1/chat/completions");

        MockHttpServletResponse response = new MockHttpServletResponse();

        FilterChain chain = (servletRequest, servletResponse) -> {
            HttpServletResponse httpResponse =
                    (HttpServletResponse) servletResponse;
            httpResponse.setStatus(200);
            httpResponse.setContentType("application/json");
            httpResponse.getWriter().write("{\"ok\":true}");
        };

        filter.doFilter(request, response, chain);

        assertNotNull(response.getHeader("X-Request-ID"));
        assertTrue(response.getHeader("X-Process-Time")
                .matches("[0-9]+\\.[0-9]{6}"));
        assertEquals("{\"ok\":true}", response.getContentAsString());
        verify(auditService).record(
                anyString(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq("POST"),
                org.mockito.ArgumentMatchers.eq("/v1/chat/completions"),
                org.mockito.ArgumentMatchers.eq(200),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.eq("mock"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq(0),
                org.mockito.ArgumentMatchers.eq("SUCCESS")
        );
    }
}
