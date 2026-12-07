package com.securegateway.tenant;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantService {

    private final TenantRepository tenantRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public TenantService(TenantRepository tenantRepository, ApiKeyRepository apiKeyRepository) {
        this.tenantRepository = tenantRepository;
        this.apiKeyRepository = apiKeyRepository;
    }

    public TenantResponse registerTenant(String tenantId, String name, String contactEmail) {
        if (tenantRepository.existsByTenantId(tenantId)) {
            throw new IllegalArgumentException("Tenant already exists: " + tenantId);
        }
        Tenant tenant = new Tenant(tenantId, name, contactEmail);
        tenantRepository.save(tenant);
        return new TenantResponse(tenant);
    }

    public TenantResponse getTenant(String tenantId) {
        Tenant tenant = tenantRepository.findByTenantId(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found: " + tenantId));
        return new TenantResponse(tenant);
    }

    public List<TenantResponse> listTenants() {
        return tenantRepository.findAll().stream()
                .map(TenantResponse::new)
                .toList();
    }

    @Transactional
    public TenantResponse updateTenantStatus(String tenantId, Tenant.Status status) {
        Tenant tenant = tenantRepository.findByTenantId(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found: " + tenantId));
        tenant.setStatus(status);
        tenantRepository.save(tenant);
        return new TenantResponse(tenant);
    }

    public ApiKeyResponse createApiKey(String tenantId, String name) {
        Tenant tenant = tenantRepository.findByTenantId(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found: " + tenantId));

        String keyPrefix = generateKeyPrefix();
        String keySecret = generateKeySecret();
        String fullKey = keyPrefix + "." + keySecret;
        String keyHash = hashKey(fullKey);

        ApiKey apiKey = new ApiKey(tenant, keyPrefix, keyHash, name);
        apiKeyRepository.save(apiKey);

        // Return the raw API key only once during creation
        return new ApiKeyResponse(keyPrefix, fullKey, name, ApiKey.KeyStatus.ACTIVE);
    }

    public List<ApiKeyResponse> listApiKeys(String tenantId) {
        Tenant tenant = tenantRepository.findByTenantId(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found: " + tenantId));
        return apiKeyRepository.findByTenantId(tenant).stream()
                .map(k -> new ApiKeyResponse(k.getKeyPrefix(), null, k.getName(), k.getStatus()))
                .toList();
    }

    public boolean revokeApiKey(String tenantId, String keyPrefix) {
        ApiKey apiKey = apiKeyRepository.findByKeyPrefix(keyPrefix)
                .orElseThrow(() -> new IllegalArgumentException("API key not found: " + keyPrefix));
        if (!tenantId.equals(apiKey.getTenant().getTenantId())) {
            throw new IllegalArgumentException("API key does not belong to tenant: " + tenantId);
        }
        apiKey.setStatus(ApiKey.KeyStatus.REVOKED);
        apiKeyRepository.save(apiKey);
        return true;
    }

    String hashKey(String fullKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(fullKey.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private String generateKeyPrefix() {
        byte[] bytes = new byte[8];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String generateKeySecret() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
