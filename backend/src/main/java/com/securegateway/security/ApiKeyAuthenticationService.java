package com.securegateway.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.securegateway.tenant.ApiKey;
import com.securegateway.tenant.ApiKeyRepository;

@Service
public class ApiKeyAuthenticationService {

    private final ApiKeyRepository apiKeyRepository;

    public ApiKeyAuthenticationService(ApiKeyRepository apiKeyRepository) {
        this.apiKeyRepository = apiKeyRepository;
    }

    @Transactional
    public Optional<TenantPrincipal> authenticate(String rawKey) {

        if (rawKey == null || rawKey.isBlank()) {
            return Optional.empty();
        }

        int separator = rawKey.indexOf('.');

        if (separator <= 0 || separator != rawKey.lastIndexOf('.')) {
            return Optional.empty();
        }

        String keyPrefix = rawKey.substring(0, separator);

        Optional<ApiKey> optionalKey =
                apiKeyRepository.findActiveByKeyPrefix(keyPrefix);

        if (optionalKey.isEmpty()) {
            return Optional.empty();
        }

        ApiKey apiKey = optionalKey.get();

        String suppliedHash = hashKey(rawKey);

        boolean valid = MessageDigest.isEqual(
                suppliedHash.getBytes(StandardCharsets.UTF_8),
                apiKey.getKeyHash().getBytes(StandardCharsets.UTF_8)
        );

        if (!valid) {
            return Optional.empty();
        }

        if (!apiKey.getTenant().isActive()) {
            throw new TenantInactiveException();
        }

        // Update usage metadata at most once a minute. Writing on every
        // request serializes all callers of the same key on one DB row.
        Instant now = Instant.now();
        Instant lastUsed = apiKey.getLastUsedAt();

        if (lastUsed == null || lastUsed.isBefore(now.minusSeconds(60))) {
            apiKey.setLastUsedAt(now);
            apiKeyRepository.save(apiKey);
        }

        return Optional.of(
                new TenantPrincipal(
                        apiKey.getTenant().getTenantId(),
                        apiKey.getKeyPrefix()
                )
        );
    }

    public static class TenantInactiveException extends RuntimeException {
        public TenantInactiveException() {
            super("Tenant is not active");
        }
    }

    private String hashKey(String rawKey) {

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    rawKey.getBytes(StandardCharsets.UTF_8)
            );

            return Base64.getEncoder().encodeToString(hash);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    "SHA-256 algorithm unavailable", e
            );
        }
    }
}
