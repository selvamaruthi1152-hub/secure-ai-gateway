package com.securegateway.tenant;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.securegateway.common.BaseEntity;

@Entity
@Table(
    name = "api_keys",
    uniqueConstraints = @UniqueConstraint(columnNames = "key_prefix")
)
public class ApiKey extends BaseEntity {

    public enum KeyStatus {
        ACTIVE, REVOKED
    }

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(
    name = "tenant_id",
    nullable = false,
    foreignKey = @ForeignKey(name = "fk_api_keys_tenant")
)
    private Tenant tenant;

    @Column(name = "key_prefix", nullable = false, length = 12)
    private String keyPrefix;

    @Column(name = "key_hash", nullable = false, length = 255)
    private String keyHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private KeyStatus status = KeyStatus.ACTIVE;

    @Column(name = "name", length = 200)
    private String name;

    @Column(name = "last_used_at")
    private java.time.Instant lastUsedAt;

    protected ApiKey() {
    }

    public ApiKey(Tenant tenant, String keyPrefix, String keyHash, String name) {
        this.tenant = tenant;
        this.keyPrefix = keyPrefix;
        this.keyHash = keyHash;
        this.name = name;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Tenant getTenant() {
        return tenant;
    }

    public void setTenant(Tenant tenant) {
        this.tenant = tenant;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public void setKeyPrefix(String keyPrefix) {
        this.keyPrefix = keyPrefix;
    }

    public String getKeyHash() {
        return keyHash;
    }

    public void setKeyHash(String keyHash) {
        this.keyHash = keyHash;
    }

    public KeyStatus getStatus() {
        return status;
    }

    public void setStatus(KeyStatus status) {
        this.status = status;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public java.time.Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public void setLastUsedAt(java.time.Instant lastUsedAt) {
        this.lastUsedAt = lastUsedAt;
    }

    public boolean isActive() {
        return status == KeyStatus.ACTIVE;
    }
}
