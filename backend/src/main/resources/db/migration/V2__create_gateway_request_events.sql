CREATE TABLE IF NOT EXISTS gateway_request_events (
    id BIGSERIAL PRIMARY KEY,
    request_id UUID NOT NULL UNIQUE,
    tenant_id VARCHAR(64),
    http_method VARCHAR(10) NOT NULL,
    endpoint VARCHAR(255) NOT NULL,
    status_code INTEGER NOT NULL,
    duration_ms BIGINT NOT NULL,
    provider VARCHAR(40) NOT NULL,
    model VARCHAR(100),
    pii_redactions INTEGER NOT NULL DEFAULT 0,
    outcome VARCHAR(40) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_gateway_events_created_at
    ON gateway_request_events (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_gateway_events_tenant_created
    ON gateway_request_events (tenant_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_gateway_events_status_created
    ON gateway_request_events (status_code, created_at DESC);
