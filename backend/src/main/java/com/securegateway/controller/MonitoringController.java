package com.securegateway.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.securegateway.audit.RequestAuditService;

@RestController
@RequestMapping("/api/v1/monitoring")
public class MonitoringController {

    private final RequestAuditService auditService;

    public MonitoringController(RequestAuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/overview")
    public ResponseEntity<Map<String, Object>> overview() {
        return ResponseEntity.ok(auditService.getOverview());
    }

    @GetMapping("/requests")
    public ResponseEntity<Map<String, Object>> requests(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String tenantId,
            @RequestParam(required = false) Integer statusCode) {

        if (page < 0 || size < 1 || size > 100) {
            return ResponseEntity.badRequest().body(
                    Map.of(
                            "error", "invalid_pagination",
                            "message", "Page must be non-negative and size must be between 1 and 100."
                    )
            );
        }

        return ResponseEntity.ok(
                auditService.getRequestPage(page, size, tenantId, statusCode)
        );
    }
}
