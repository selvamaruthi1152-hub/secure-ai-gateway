package com.securegateway.tenant;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    Optional<Tenant> findByTenantId(String tenantId);

    boolean existsByTenantId(String tenantId);

    @Query("SELECT t FROM Tenant t WHERE t.tenantId = :tenantId AND t.status = 'ACTIVE'")
    Optional<Tenant> findActiveByTenantId(@Param("tenantId") String tenantId);

}
