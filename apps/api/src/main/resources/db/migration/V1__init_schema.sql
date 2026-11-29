-- InfraCare V1 Schema Migration
-- All timestamps are UTC timestamptz. Enumerated states enforced via CHECK constraints.

CREATE SEQUENCE incident_ref_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE ticket_ref_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE worker_task_ref_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE app_user (
    id            UUID PRIMARY KEY,
    username      VARCHAR(64) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name  VARCHAR(128) NOT NULL,
    email         VARCHAR(255) NOT NULL,
    role          VARCHAR(16) NOT NULL CHECK (role IN ('VIEWER', 'ENGINEER', 'LEAD', 'ADMIN')),
    enabled       BOOLEAN NOT NULL DEFAULT TRUE,
    failed_logins INTEGER NOT NULL DEFAULT 0,
    locked_until  TIMESTAMPTZ,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX ux_app_user_username_ci ON app_user (LOWER(username));

CREATE TABLE customer (
    id             UUID PRIMARY KEY,
    customer_key   VARCHAR(64) NOT NULL UNIQUE,
    name           VARCHAR(128) NOT NULL,
    description    TEXT,
    kind           VARCHAR(16) NOT NULL CHECK (kind IN ('CUSTOMER', 'INTERNAL')),
    status         VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE')),
    is_sample_data BOOLEAN NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE asset (
    id          UUID PRIMARY KEY,
    customer_id UUID NOT NULL REFERENCES customer (id),
    name        VARCHAR(128) NOT NULL,
    asset_type  VARCHAR(32) NOT NULL,
    hostname    VARCHAR(255) NOT NULL,
    environment VARCHAR(32) NOT NULL,
    status      VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE', 'MAINTENANCE')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX ix_asset_customer_id ON asset (customer_id);

CREATE TABLE service (
    id                  UUID PRIMARY KEY,
    customer_id         UUID NOT NULL REFERENCES customer (id),
    asset_id            UUID REFERENCES asset (id),
    service_key         VARCHAR(64) NOT NULL,
    name                VARCHAR(128) NOT NULL,
    service_type        VARCHAR(16) NOT NULL CHECK (service_type IN ('WEB', 'API', 'DATABASE', 'NETWORK', 'HOST', 'PLATFORM')),
    environment         VARCHAR(32) NOT NULL,
    endpoint            VARCHAR(512),
    health_check_type   VARCHAR(16) NOT NULL CHECK (health_check_type IN ('HTTP', 'TCP', 'NONE')),
    health_check_target VARCHAR(512),
    container_ref       VARCHAR(128),
    criticality         VARCHAR(16) NOT NULL CHECK (criticality IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    owner_team          VARCHAR(128),
    tags                TEXT[] NOT NULL DEFAULT '{}',
    description         TEXT,
    status              VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (customer_id, service_key)
);

CREATE INDEX ix_service_customer_id ON service (customer_id);
CREATE INDEX ix_service_asset_id ON service (asset_id);

CREATE TABLE service_dependency (
    service_id            UUID NOT NULL REFERENCES service (id) ON DELETE CASCADE,
    depends_on_service_id UUID NOT NULL REFERENCES service (id) ON DELETE CASCADE,
    PRIMARY KEY (service_id, depends_on_service_id),
    CHECK (service_id <> depends_on_service_id)
);

CREATE INDEX ix_service_dep_depends_on ON service_dependency (depends_on_service_id);

CREATE TABLE alert_event (
    id             UUID PRIMARY KEY,
    fingerprint    VARCHAR(128) NOT NULL,
    customer_id    UUID REFERENCES customer (id),
    service_id     UUID REFERENCES service (id),
    alert_name     VARCHAR(128) NOT NULL,
    severity       VARCHAR(16) NOT NULL,
    status         VARCHAR(16) NOT NULL CHECK (status IN ('firing', 'resolved')),
    mapping_status VARCHAR(32) NOT NULL CHECK (mapping_status IN ('MAPPED', 'UNMAPPED', 'SUPPRESSED_MAINTENANCE')),
    summary        TEXT,
    description    TEXT,
    labels         JSONB NOT NULL DEFAULT '{}'::jsonb,
    annotations    JSONB NOT NULL DEFAULT '{}'::jsonb,
    starts_at      TIMESTAMPTZ NOT NULL,
    ends_at        TIMESTAMPTZ,
    received_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    generator_url  TEXT
);

CREATE UNIQUE INDEX ux_alert_event_dedupe
    ON alert_event (fingerprint, status, starts_at, COALESCE(ends_at, '1970-01-01T00:00:00Z'::timestamptz));
CREATE INDEX ix_alert_event_customer ON alert_event (customer_id);
CREATE INDEX ix_alert_event_service ON alert_event (service_id);
CREATE INDEX ix_alert_event_received ON alert_event (received_at DESC);

CREATE TABLE incident (
    id                 UUID PRIMARY KEY,
    reference          VARCHAR(24) NOT NULL UNIQUE,
    customer_id        UUID NOT NULL REFERENCES customer (id),
    service_id         UUID NOT NULL REFERENCES service (id),
    title              VARCHAR(255) NOT NULL,
    description        TEXT,
    severity           VARCHAR(16) NOT NULL CHECK (severity IN ('INFO', 'LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    priority           VARCHAR(8) NOT NULL CHECK (priority IN ('P1', 'P2', 'P3', 'P4')),
    status             VARCHAR(24) NOT NULL CHECK (status IN ('OPEN', 'ACKNOWLEDGED', 'INVESTIGATING', 'AWAITING_APPROVAL', 'RECOVERING', 'RESOLVED', 'CLOSED')),
    source             VARCHAR(16) NOT NULL CHECK (source IN ('ALERT', 'MANUAL')),
    dedupe_key         VARCHAR(255),
    assignee_id        UUID REFERENCES app_user (id),
    reporter           VARCHAR(128) NOT NULL,
    detected_at        TIMESTAMPTZ NOT NULL,
    acknowledged_at    TIMESTAMPTZ,
    resolved_at        TIMESTAMPTZ,
    closed_at          TIMESTAMPTZ,
    last_seen_at       TIMESTAMPTZ NOT NULL,
    alert_resolved_at  TIMESTAMPTZ,
    resolution_type    VARCHAR(32) CHECK (resolution_type IN ('AUTO_ALERT_CLEARED', 'RECOVERY_VERIFIED', 'MANUAL')),
    resolution_notes   TEXT,
    ack_due_at         TIMESTAMPTZ,
    resolve_due_at     TIMESTAMPTZ,
    sla_paused_seconds BIGINT NOT NULL DEFAULT 0,
    sla_paused_at      TIMESTAMPTZ,
    labels             JSONB NOT NULL DEFAULT '{}'::jsonb,
    version            BIGINT NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX ux_incident_active_dedupe
    ON incident (dedupe_key)
    WHERE dedupe_key IS NOT NULL AND status NOT IN ('RESOLVED', 'CLOSED');

CREATE INDEX ix_incident_customer_id ON incident (customer_id);
CREATE INDEX ix_incident_service_id ON incident (service_id);
CREATE INDEX ix_incident_status ON incident (status);
CREATE INDEX ix_incident_assignee_id ON incident (assignee_id);
CREATE INDEX ix_incident_dedupe_key ON incident (dedupe_key);
CREATE INDEX ix_incident_detected_at ON incident (detected_at DESC);

CREATE TABLE incident_comment (
    id          UUID PRIMARY KEY,
    incident_id UUID NOT NULL REFERENCES incident (id) ON DELETE CASCADE,
    author_id   UUID NOT NULL REFERENCES app_user (id),
    body        VARCHAR(4000) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX ix_incident_comment_incident ON incident_comment (incident_id, created_at);

CREATE TABLE incident_link (
    id          UUID PRIMARY KEY,
    incident_id UUID NOT NULL REFERENCES incident (id) ON DELETE CASCADE,
    linked_type VARCHAR(16) NOT NULL CHECK (linked_type IN ('INCIDENT', 'TICKET')),
    linked_id   UUID NOT NULL,
    link_type   VARCHAR(32) NOT NULL CHECK (link_type IN ('RELATED', 'CAUSED_BY_UPSTREAM', 'DUPLICATE_OF', 'TICKET')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (incident_id, linked_type, linked_id, link_type)
);

CREATE INDEX ix_incident_link_incident ON incident_link (incident_id);
CREATE INDEX ix_incident_link_target ON incident_link (linked_id);

CREATE TABLE audit_event (
    id          BIGSERIAL PRIMARY KEY,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actor_type  VARCHAR(16) NOT NULL CHECK (actor_type IN ('USER', 'SYSTEM', 'WORKER', 'ALERTMANAGER')),
    actor_id    VARCHAR(128) NOT NULL,
    event_type  VARCHAR(64) NOT NULL,
    entity_type VARCHAR(64) NOT NULL,
    entity_id   VARCHAR(128) NOT NULL,
    incident_id UUID REFERENCES incident (id),
    request_id  VARCHAR(64),
    details     JSONB NOT NULL DEFAULT '{}'::jsonb,
    prev_hash   VARCHAR(64),
    hash        VARCHAR(64)
);

CREATE INDEX ix_audit_event_incident ON audit_event (incident_id, occurred_at);
CREATE INDEX ix_audit_event_occurred ON audit_event (occurred_at DESC);
CREATE INDEX ix_audit_event_entity ON audit_event (entity_type, entity_id);

CREATE OR REPLACE FUNCTION prevent_audit_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'audit_event table is append-only; % is not permitted', TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_event_immutable_ud
    BEFORE UPDATE OR DELETE ON audit_event
    FOR EACH ROW EXECUTE FUNCTION prevent_audit_mutation();

CREATE TRIGGER trg_audit_event_immutable_trunc
    BEFORE TRUNCATE ON audit_event
    FOR EACH STATEMENT EXECUTE FUNCTION prevent_audit_mutation();

CREATE TABLE worker_task (
    id                  UUID PRIMARY KEY,
    reference           VARCHAR(24) NOT NULL UNIQUE,
    task_type           VARCHAR(32) NOT NULL CHECK (task_type IN ('DIAGNOSTIC_SNAPSHOT', 'RECOVERY_ACTION', 'LAB_ACTION')),
    incident_id         UUID REFERENCES incident (id),
    service_id          UUID NOT NULL REFERENCES service (id),
    action_id           VARCHAR(64) NOT NULL,
    status              VARCHAR(32) NOT NULL CHECK (status IN (
        'REQUESTED', 'APPROVED', 'REJECTED', 'CANCELLED', 'EXPIRED',
        'RUNNING', 'EXECUTED', 'EXECUTION_FAILED', 'TIMED_OUT',
        'VERIFYING', 'VERIFIED', 'VERIFICATION_FAILED', 'VERIFICATION_UNAVAILABLE'
    )),
    reason              TEXT,
    requested_by        UUID REFERENCES app_user (id),
    requested_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    approved_by         UUID REFERENCES app_user (id),
    approved_at         TIMESTAMPTZ,
    approval_expires_at TIMESTAMPTZ,
    claimed_at          TIMESTAMPTZ,
    claimed_by          VARCHAR(128),
    started_at          TIMESTAMPTZ,
    finished_at         TIMESTAMPTZ,
    execution_result    JSONB,
    verification_result VARCHAR(32),
    verification_detail JSONB,
    correlation_id      VARCHAR(64),
    version             BIGINT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX ux_worker_task_active_service
    ON worker_task (service_id)
    WHERE task_type IN ('RECOVERY_ACTION', 'LAB_ACTION')
      AND status IN ('REQUESTED', 'APPROVED', 'RUNNING', 'EXECUTED', 'VERIFYING');

CREATE INDEX ix_worker_task_incident ON worker_task (incident_id);
CREATE INDEX ix_worker_task_service ON worker_task (service_id);
CREATE INDEX ix_worker_task_status ON worker_task (status);

CREATE TABLE diagnostic_evidence (
    id             UUID PRIMARY KEY,
    incident_id    UUID NOT NULL REFERENCES incident (id) ON DELETE CASCADE,
    collector      VARCHAR(32) NOT NULL,
    name           VARCHAR(128) NOT NULL,
    classification VARCHAR(16) NOT NULL CHECK (classification IN ('OBSERVED', 'LIKELY', 'SUGGESTED')),
    payload        JSONB NOT NULL DEFAULT '{}'::jsonb,
    collected_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX ix_diagnostic_evidence_incident ON diagnostic_evidence (incident_id, collected_at DESC);

CREATE TABLE sla_policy (
    priority        VARCHAR(8) PRIMARY KEY CHECK (priority IN ('P1', 'P2', 'P3', 'P4')),
    ack_minutes     INTEGER NOT NULL CHECK (ack_minutes > 0),
    resolve_minutes INTEGER NOT NULL CHECK (resolve_minutes > 0),
    is_sample       BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE slo_target (
    service_id     UUID PRIMARY KEY REFERENCES service (id) ON DELETE CASCADE,
    target_percent NUMERIC(6, 3) NOT NULL CHECK (target_percent > 0 AND target_percent <= 100),
    window_days    INTEGER NOT NULL CHECK (window_days IN (1, 7, 30)),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE maintenance_window (
    id                      UUID PRIMARY KEY,
    scope                   VARCHAR(16) NOT NULL CHECK (scope IN ('SERVICE', 'CUSTOMER')),
    customer_id             UUID NOT NULL REFERENCES customer (id),
    service_id              UUID REFERENCES service (id),
    starts_at               TIMESTAMPTZ NOT NULL,
    ends_at                 TIMESTAMPTZ NOT NULL,
    reason                  TEXT NOT NULL,
    created_by              UUID NOT NULL REFERENCES app_user (id),
    alertmanager_silence_id VARCHAR(128),
    status                  VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'CANCELLED', 'EXPIRED')),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    cancelled_at            TIMESTAMPTZ,
    CHECK (ends_at > starts_at)
);

CREATE INDEX ix_maintenance_window_customer ON maintenance_window (customer_id);
CREATE INDEX ix_maintenance_window_service ON maintenance_window (service_id);
CREATE INDEX ix_maintenance_window_status_time ON maintenance_window (status, starts_at, ends_at);

CREATE TABLE support_ticket (
    id               UUID PRIMARY KEY,
    reference        VARCHAR(24) NOT NULL UNIQUE,
    customer_id      UUID NOT NULL REFERENCES customer (id),
    service_id       UUID REFERENCES service (id),
    subject          VARCHAR(255) NOT NULL,
    description      TEXT NOT NULL,
    category         VARCHAR(64) NOT NULL,
    priority         VARCHAR(8) NOT NULL CHECK (priority IN ('P1', 'P2', 'P3', 'P4')),
    status           VARCHAR(24) NOT NULL CHECK (status IN ('NEW', 'IN_PROGRESS', 'WAITING_ON_CUSTOMER', 'RESOLVED', 'CLOSED')),
    assignee_id      UUID REFERENCES app_user (id),
    reporter_id      UUID REFERENCES app_user (id),
    resolution_notes TEXT,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at      TIMESTAMPTZ,
    version          BIGINT NOT NULL DEFAULT 0,
    search_vector    TSVECTOR GENERATED ALWAYS AS (
        to_tsvector('english', COALESCE(reference, '') || ' ' || COALESCE(subject, '') || ' ' || COALESCE(description, ''))
    ) STORED
);

CREATE INDEX ix_support_ticket_customer ON support_ticket (customer_id);
CREATE INDEX ix_support_ticket_service ON support_ticket (service_id);
CREATE INDEX ix_support_ticket_search ON support_ticket USING GIN (search_vector);

CREATE TABLE ticket_incident (
    ticket_id   UUID NOT NULL REFERENCES support_ticket (id) ON DELETE CASCADE,
    incident_id UUID NOT NULL REFERENCES incident (id) ON DELETE CASCADE,
    PRIMARY KEY (ticket_id, incident_id)
);

CREATE INDEX ix_ticket_incident_incident ON ticket_incident (incident_id);

CREATE TABLE ticket_note (
    id         UUID PRIMARY KEY,
    ticket_id  UUID NOT NULL REFERENCES support_ticket (id) ON DELETE CASCADE,
    author_id  UUID NOT NULL REFERENCES app_user (id),
    body       VARCHAR(4000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX ix_ticket_note_ticket ON ticket_note (ticket_id, created_at);

CREATE TABLE knowledge_article (
    id               UUID PRIMARY KEY,
    title            VARCHAR(255) NOT NULL,
    body_markdown    TEXT NOT NULL,
    tags             TEXT[] NOT NULL DEFAULT '{}',
    author_id        UUID REFERENCES app_user (id),
    last_reviewed_at TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    search_vector    TSVECTOR GENERATED ALWAYS AS (
        to_tsvector('english', COALESCE(title, '') || ' ' || COALESCE(body_markdown, ''))
    ) STORED
);

CREATE INDEX ix_knowledge_article_search ON knowledge_article USING GIN (search_vector);

CREATE TABLE post_incident_review (
    id             UUID PRIMARY KEY,
    incident_id    UUID NOT NULL UNIQUE REFERENCES incident (id) ON DELETE CASCADE,
    draft_markdown TEXT NOT NULL,
    impact         TEXT,
    root_cause     TEXT,
    went_well      TEXT,
    improvements   TEXT,
    action_items   JSONB NOT NULL DEFAULT '[]'::jsonb,
    status         VARCHAR(16) NOT NULL CHECK (status IN ('DRAFT', 'FINAL')),
    author_id      UUID REFERENCES app_user (id),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    finalized_at   TIMESTAMPTZ
);

CREATE TABLE notification_outbox (
    id              UUID PRIMARY KEY,
    channel         VARCHAR(16) NOT NULL CHECK (channel IN ('EMAIL')),
    recipient       VARCHAR(255) NOT NULL,
    subject         VARCHAR(255) NOT NULL,
    body            TEXT NOT NULL,
    status          VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    attempts        INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_error      TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    sent_at         TIMESTAMPTZ
);

CREATE INDEX ix_notification_outbox_status ON notification_outbox (status, next_attempt_at);

CREATE TABLE saved_filter (
    id         UUID PRIMARY KEY,
    owner_id   UUID REFERENCES app_user (id) ON DELETE CASCADE,
    name       VARCHAR(128) NOT NULL,
    definition JSONB NOT NULL,
    is_system  BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX ix_saved_filter_owner ON saved_filter (owner_id);

CREATE TABLE pipeline_heartbeat (
    id               INTEGER PRIMARY KEY CHECK (id = 1),
    last_received_at TIMESTAMPTZ NOT NULL
);
