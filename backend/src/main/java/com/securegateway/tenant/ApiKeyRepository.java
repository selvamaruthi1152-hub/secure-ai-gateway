package com.securegateway.tenant;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ApiKeyRepository extends JpaRepository<ApiKey, UUID> {

    Optional<ApiKey> findByKeyPrefix(String keyPrefix);

    List<ApiKey> findByTenantId(Tenant tenant);

    @Query("""
            SELECT k
            FROM ApiKey k
            JOIN FETCH k.tenant
            WHERE k.keyPrefix = :keyPrefix
              AND k.status = 'ACTIVE'
            """)
    Optional<ApiKey> findActiveByKeyPrefix(@Param("keyPrefix") String keyPrefix);

    boolean existsByKeyPrefix(String keyPrefix);
}
