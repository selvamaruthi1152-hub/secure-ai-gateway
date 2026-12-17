package com.securegateway.audit;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class RequestAuditService {

    private static final Logger logger =
            LoggerFactory.getLogger(RequestAuditService.class);

    private final JdbcTemplate jdbcTemplate;

    public RequestAuditService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Async("auditExecutor")
    public void record(
            String requestId,
            String tenantId,
            String method,
            String endpoint,
            int statusCode,
            long durationMs,
            String provider,
            String model,
            int piiRedactions,
            String outcome) {

        try {
            jdbcTemplate.update("""
                INSERT INTO gateway_request_events (
                    request_id,
                    tenant_id,
                    http_method,
                    endpoint,
                    status_code,
                    duration_ms,
                    provider,
                    model,
                    pii_redactions,
                    outcome
                )
                VALUES (?::uuid, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.fromString(requestId),
                tenantId,
                method,
                endpoint,
                statusCode,
                durationMs,
                provider,
                model,
                piiRedactions,
                outcome
            );
        } catch (Exception exception) {
            logger.error(
                    "Could not persist gateway request audit event {}",
                    requestId,
                    exception
            );
        }
    }

    public Map<String, Object> getOverview() {
        return jdbcTemplate.queryForMap("""
            SELECT
                COUNT(*) AS total_requests,
                COUNT(*) FILTER (
                    WHERE status_code >= 200 AND status_code < 300
                ) AS successful_requests,
                COUNT(*) FILTER (
                    WHERE status_code >= 400
                ) AS failed_requests,
                COUNT(*) FILTER (
                    WHERE status_code = 429
                ) AS rate_limited_requests,
                COUNT(DISTINCT tenant_id) FILTER (
                    WHERE tenant_id IS NOT NULL
                ) AS active_tenants,
                COALESCE(ROUND(AVG(duration_ms)::numeric, 2), 0)
                    AS average_latency_ms,
                COALESCE(
                    ROUND(
                        percentile_cont(0.95)
                        WITHIN GROUP (ORDER BY duration_ms)::numeric,
                        2
                    ),
                    0
                ) AS p95_latency_ms,
                COALESCE(SUM(pii_redactions), 0) AS pii_redactions
            FROM gateway_request_events
            WHERE created_at >= CURRENT_TIMESTAMP - INTERVAL '24 hours'
            """);
    }

    public Map<String, Object> getRequestPage(
            int page,
            int size,
            String tenantId,
            Integer statusCode) {

        StringBuilder where = new StringBuilder(
                " WHERE created_at >= CURRENT_TIMESTAMP - INTERVAL '7 days' "
        );

        if (tenantId != null && !tenantId.isBlank()) {
            where.append(" AND tenant_id = ? ");
        }

        if (statusCode != null) {
            where.append(" AND status_code = ? ");
        }

        List<Object> parameters = new java.util.ArrayList<>();

        if (tenantId != null && !tenantId.isBlank()) {
            parameters.add(tenantId);
        }

        if (statusCode != null) {
            parameters.add(statusCode);
        }

        String countSql =
                "SELECT COUNT(*) FROM gateway_request_events" + where;

        Long total = jdbcTemplate.queryForObject(
                countSql,
                Long.class,
                parameters.toArray()
        );

        String dataSql = """
            SELECT
                request_id,
                tenant_id,
                http_method,
                endpoint,
                status_code,
                duration_ms,
                provider,
                model,
                pii_redactions,
                outcome,
                created_at
            FROM gateway_request_events
            """ + where + """
            ORDER BY created_at DESC
            LIMIT ? OFFSET ?
            """;

        List<Object> dataParameters = new java.util.ArrayList<>(parameters);
        dataParameters.add(size);
        dataParameters.add((long) page * size);

        List<Map<String, Object>> content = jdbcTemplate.queryForList(
                dataSql,
                dataParameters.toArray()
        );

        return Map.of(
                "content", content,
                "page", page,
                "size", size,
                "totalElements", total == null ? 0L : total,
                "totalPages",
                total == null ? 0L : (long) Math.ceil(total / (double) size)
        );
    }
}
