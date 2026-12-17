package com.securegateway.tenant;

import jakarta.validation.constraints.Size;

public class ApiKeyCreateRequest {

    // Optional: the tenant is identified by the path variable. When supplied,
    // it must match the path to avoid accidental cross-tenant key creation.
    @Size(max = 64)
    private String tenantId;

    @Size(max = 200)
    private String name;

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
