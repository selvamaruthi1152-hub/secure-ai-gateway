package com.securegateway.security;

import java.util.Optional;

public class TenantContext {

    private static final ThreadLocal<String> currentTenantId = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void setTenantId(String tenantId) {
        currentTenantId.set(tenantId);
    }

    public static Optional<String> getTenantId() {
        return Optional.ofNullable(currentTenantId.get());
    }

    public static void clear() {
        currentTenantId.remove();
    }
}
