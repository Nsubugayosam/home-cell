CREATE SCHEMA IF NOT EXISTS audit_schema;

CREATE TABLE IF NOT EXISTS audit_schema.audit_events (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    event_id character varying(100) NOT NULL,
    event_type character varying(100) NOT NULL,
    topic character varying(100) NOT NULL,
    producer character varying(100),
    aggregate_id character varying(100),
    actor_id character varying(100),
    correlation_id character varying(100),
    occurred_at timestamp without time zone,
    payload_json text NOT NULL,
    recorded_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT audit_events_pkey PRIMARY KEY (id),
    CONSTRAINT uq_audit_events_event_id UNIQUE (event_id)
);

CREATE INDEX IF NOT EXISTS idx_audit_events_recorded ON audit_schema.audit_events (recorded_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_events_type ON audit_schema.audit_events (event_type);
CREATE INDEX IF NOT EXISTS idx_audit_events_aggregate ON audit_schema.audit_events (aggregate_id);
CREATE INDEX IF NOT EXISTS idx_audit_events_correlation ON audit_schema.audit_events (correlation_id);
