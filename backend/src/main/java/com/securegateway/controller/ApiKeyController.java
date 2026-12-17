package com.securegateway.controller;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.securegateway.tenant.ApiKeyCreateRequest;
import com.securegateway.tenant.ApiKeyResponse;
import com.securegateway.tenant.TenantService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/api-keys")
public class ApiKeyController {

    private final TenantService tenantService;

    public ApiKeyController(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    @PostMapping
    public ResponseEntity<ApiKeyResponse> createApiKey(
            @PathVariable String tenantId,
            @Valid @RequestBody ApiKeyCreateRequest request) {

        if (request.getTenantId() != null
                && !request.getTenantId().isBlank()
                && !tenantId.equals(request.getTenantId())) {
            throw new IllegalArgumentException(
                    "Body tenantId does not match the requested tenant"
            );
        }

        ApiKeyResponse response = tenantService.createApiKey(tenantId, request.getName());

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{keyPrefix}")
                .buildAndExpand(response.getKeyPrefix())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public ResponseEntity<List<ApiKeyResponse>> listApiKeys(@PathVariable String tenantId) {
        return ResponseEntity.ok(tenantService.listApiKeys(tenantId));
    }

    @DeleteMapping("/{keyPrefix}")
    public ResponseEntity<Void> revokeApiKey(
            @PathVariable String tenantId,
            @PathVariable String keyPrefix) {

        tenantService.revokeApiKey(tenantId, keyPrefix);
        return ResponseEntity.noContent().build();
    }
}
