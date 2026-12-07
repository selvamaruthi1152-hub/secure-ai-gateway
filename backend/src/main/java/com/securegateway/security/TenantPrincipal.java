package com.securegateway.security;

public class TenantPrincipal {

    private final String tenantId;
    private final String keyPrefix;

    public TenantPrincipal(String tenantId, String keyPrefix) {
        this.tenantId = tenantId;
        this.keyPrefix = keyPrefix;
    }

    public String getTenantId() {
        return tenantId;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }
}
