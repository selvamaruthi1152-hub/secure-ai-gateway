package com.securegateway.tenant;

import java.util.List;

import org.springframework.stereotype.Service;

@Service
public class ApiKeyService {

    private final ApiKeyRepository apiKeyRepository;
    private final TenantRepository tenantRepository;

    public ApiKeyService(ApiKeyRepository apiKeyRepository, TenantRepository tenantRepository) {
        this.apiKeyRepository = apiKeyRepository;
        this.tenantRepository = tenantRepository;
    }

    public List<ApiKey> getApiKeysForTenant(String tenantId) {
        Tenant tenant = tenantRepository.findByTenantId(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found: " + tenantId));
        return apiKeyRepository.findByTenantId(tenant);
    }

    public ApiKey getApiKey(String keyPrefix) {
        return apiKeyRepository.findByKeyPrefix(keyPrefix)
                .orElseThrow(() -> new IllegalArgumentException("API key not found: " + keyPrefix));
    }

    public boolean existsByKeyPrefix(String keyPrefix) {
        return apiKeyRepository.existsByKeyPrefix(keyPrefix);
    }

    public void updateLastUsedAt(String keyPrefix) {
        ApiKey apiKey = apiKeyRepository.findByKeyPrefix(keyPrefix)
                .orElseThrow(() -> new IllegalArgumentException("API key not found: " + keyPrefix));
        apiKey.setLastUsedAt(java.time.Instant.now());
        apiKeyRepository.save(apiKey);
    }
}
