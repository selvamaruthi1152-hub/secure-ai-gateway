package com.securegateway.controller;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.securegateway.tenant.ApiKeyCreateRequest;
import com.securegateway.tenant.ApiKeyResponse;
import com.securegateway.tenant.TenantRegistrationRequest;
import com.securegateway.tenant.TenantResponse;
import com.securegateway.tenant.TenantService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/tenants")
public class TenantController {

    private final TenantService tenantService;

    public TenantController(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    @PostMapping
    public ResponseEntity<TenantResponse> registerTenant(
            @Valid @RequestBody TenantRegistrationRequest request) {

        TenantResponse response = tenantService.registerTenant(
                request.getTenantId(),
                request.getName(),
                request.getContactEmail());

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{tenantId}")
                .buildAndExpand(response.getTenantId())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/{tenantId}")
    public ResponseEntity<TenantResponse> getTenant(@PathVariable String tenantId) {
        return ResponseEntity.ok(tenantService.getTenant(tenantId));
    }

    @GetMapping
    public ResponseEntity<List<TenantResponse>> listTenants() {
        return ResponseEntity.ok(tenantService.listTenants());
    }

    @PutMapping("/{tenantId}/status")
    public ResponseEntity<TenantResponse> updateTenantStatus(
            @PathVariable String tenantId,
            @RequestBody com.securegateway.tenant.TenantStatusRequest request) {

        TenantService svc = tenantService;
        TenantResponse response = svc.updateTenantStatus(tenantId,
                com.securegateway.tenant.Tenant.Status.valueOf(request.getStatus()));
        return ResponseEntity.ok(response);
    }
}
