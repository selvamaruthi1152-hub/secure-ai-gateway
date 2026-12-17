package com.securegateway.tenant;

import jakarta.validation.constraints.NotNull;

public class TenantStatusRequest {

    @NotNull(message = "Status is required")
    private Tenant.Status status;

    public Tenant.Status getStatus() {
        return status;
    }

    public void setStatus(Tenant.Status status) {
        this.status = status;
    }
}
