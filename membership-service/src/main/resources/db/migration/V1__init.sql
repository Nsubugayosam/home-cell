CREATE SCHEMA IF NOT EXISTS membership_schema;

-- Authoritative membership requests (Doc 11 §28-29).
-- user_id and cell_id are logical references to identity_schema and cell_schema (no cross-schema FKs).
CREATE TABLE IF NOT EXISTS membership_schema.membership_requests (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    cell_id uuid NOT NULL,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    reason character varying(500),
    created_at timestamp without time zone NOT NULL,
    updated_at timestamp without time zone,
    reviewed_at timestamp without time zone,
    reviewed_by uuid,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT membership_requests_pkey PRIMARY KEY (id),
    CONSTRAINT chk_membership_requests_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying, 'CANCELLED'::character varying])::text[])))
);

-- At most one PENDING request per (user_id, cell_id) — prevents duplicate concurrent requests (SRS FR-010).
CREATE UNIQUE INDEX IF NOT EXISTS uq_membership_requests_pending
    ON membership_schema.membership_requests (user_id, cell_id)
    WHERE status = 'PENDING';

-- Authoritative memberships (Doc 11 §30-31).
CREATE TABLE IF NOT EXISTS membership_schema.memberships (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    cell_id uuid NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    joined_at timestamp without time zone NOT NULL,
    ended_at timestamp without time zone,
    created_at timestamp without time zone NOT NULL,
    updated_at timestamp without time zone,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT memberships_pkey PRIMARY KEY (id),
    CONSTRAINT chk_memberships_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'ENDED'::character varying, 'SUSPENDED'::character varying])::text[])))
);

-- At most one ACTIVE membership per user across cells at any time.
CREATE UNIQUE INDEX IF NOT EXISTS uq_memberships_active_user
    ON membership_schema.memberships (user_id)
    WHERE status = 'ACTIVE';

CREATE TABLE IF NOT EXISTS membership_schema.membership_history (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    membership_id uuid NOT NULL,
    old_status character varying(20),
    new_status character varying(20) NOT NULL,
    changed_by uuid,
    changed_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    reason character varying(500),
    CONSTRAINT membership_history_pkey PRIMARY KEY (id),
    CONSTRAINT membership_history_membership_id_fkey FOREIGN KEY (membership_id) REFERENCES membership_schema.memberships(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS membership_schema.cell_transfer_requests (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    membership_id uuid NOT NULL,
    user_id uuid NOT NULL,
    from_cell_id uuid NOT NULL,
    to_cell_id uuid NOT NULL,
    status character varying(20) DEFAULT 'APPROVED'::character varying NOT NULL,
    reason character varying(500),
    requested_by uuid,
    reviewed_by uuid,
    reviewed_at timestamp without time zone,
    created_at timestamp without time zone NOT NULL,
    updated_at timestamp without time zone,
    CONSTRAINT cell_transfer_requests_pkey PRIMARY KEY (id),
    CONSTRAINT cell_transfer_requests_membership_id_fkey FOREIGN KEY (membership_id) REFERENCES membership_schema.memberships(id) ON DELETE CASCADE,
    CONSTRAINT chk_cell_transfer_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying, 'CANCELLED'::character varying])::text[])))
);

-- Local event-sourced projection of cell status from church.cell.events (Doc 7 §67, Doc 11 §40).
CREATE TABLE IF NOT EXISTS membership_schema.cell_status_projection (
    cell_id uuid NOT NULL,
    status character varying(20) NOT NULL,
    accepting_members boolean DEFAULT true NOT NULL,
    capacity integer,
    updated_at timestamp without time zone NOT NULL,
    CONSTRAINT cell_status_projection_pkey PRIMARY KEY (cell_id)
);

CREATE INDEX IF NOT EXISTS idx_membership_requests_user ON membership_schema.membership_requests USING btree (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_membership_requests_cell ON membership_schema.membership_requests USING btree (cell_id, status);
CREATE INDEX IF NOT EXISTS idx_memberships_cell ON membership_schema.memberships USING btree (cell_id, status);
CREATE INDEX IF NOT EXISTS idx_membership_history_membership ON membership_schema.membership_history USING btree (membership_id, changed_at DESC);
