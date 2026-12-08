CREATE SCHEMA IF NOT EXISTS cell_schema;

CREATE TABLE IF NOT EXISTS cell_schema.cells (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    name character varying(255) NOT NULL,
    description character varying(1000),
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    capacity integer NOT NULL,
    accepting_members boolean DEFAULT true NOT NULL,
    created_by uuid,
    created_at timestamp without time zone NOT NULL,
    updated_at timestamp without time zone,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT cells_pkey PRIMARY KEY (id),
    CONSTRAINT chk_cells_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'ACTIVE'::character varying, 'INACTIVE'::character varying, 'ARCHIVED'::character varying])::text[]))),
    CONSTRAINT chk_cells_capacity CHECK (capacity > 0)
);

CREATE TABLE IF NOT EXISTS cell_schema.cell_locations (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    cell_id uuid NOT NULL,
    latitude numeric(9,6) NOT NULL,
    longitude numeric(9,6) NOT NULL,
    location_type character varying(20) DEFAULT 'PRIVATE'::character varying NOT NULL,
    accuracy_meters integer,
    created_at timestamp without time zone NOT NULL,
    updated_at timestamp without time zone,
    CONSTRAINT cell_locations_pkey PRIMARY KEY (id),
    CONSTRAINT uq_cell_locations_cell_id UNIQUE (cell_id),
    CONSTRAINT cell_locations_cell_id_fkey FOREIGN KEY (cell_id) REFERENCES cell_schema.cells(id) ON DELETE CASCADE,
    CONSTRAINT chk_cell_locations_latitude CHECK (latitude >= -90 AND latitude <= 90),
    CONSTRAINT chk_cell_locations_longitude CHECK (longitude >= -180 AND longitude <= 180),
    CONSTRAINT chk_cell_locations_type CHECK (((location_type)::text = ANY ((ARRAY['PRIVATE'::character varying, 'PUBLIC'::character varying, 'APPROXIMATE'::character varying])::text[])))
);

CREATE TABLE IF NOT EXISTS cell_schema.cell_schedules (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    cell_id uuid NOT NULL,
    day_of_week character varying(10) NOT NULL,
    start_time time without time zone NOT NULL,
    end_time time without time zone NOT NULL,
    frequency character varying(20) DEFAULT 'WEEKLY'::character varying NOT NULL,
    timezone character varying(50) DEFAULT 'UTC'::character varying NOT NULL,
    created_at timestamp without time zone NOT NULL,
    updated_at timestamp without time zone,
    CONSTRAINT cell_schedules_pkey PRIMARY KEY (id),
    CONSTRAINT cell_schedules_cell_id_fkey FOREIGN KEY (cell_id) REFERENCES cell_schema.cells(id) ON DELETE CASCADE,
    CONSTRAINT chk_cell_schedules_day CHECK (((day_of_week)::text = ANY ((ARRAY['MONDAY'::character varying, 'TUESDAY'::character varying, 'WEDNESDAY'::character varying, 'THURSDAY'::character varying, 'FRIDAY'::character varying, 'SATURDAY'::character varying, 'SUNDAY'::character varying])::text[])))
);

-- Logical reference to identity_schema.users(id) — no cross-schema FK, matching the platform's
-- Kafka-only / no-shared-tables service isolation rule already applied in authentication-service.
CREATE TABLE IF NOT EXISTS cell_schema.cell_leaders (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    cell_id uuid NOT NULL,
    user_id uuid NOT NULL,
    role_type character varying(30) DEFAULT 'LEADER'::character varying NOT NULL,
    start_date date NOT NULL,
    end_date date,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_at timestamp without time zone NOT NULL,
    CONSTRAINT cell_leaders_pkey PRIMARY KEY (id),
    CONSTRAINT cell_leaders_cell_id_fkey FOREIGN KEY (cell_id) REFERENCES cell_schema.cells(id) ON DELETE CASCADE,
    CONSTRAINT chk_cell_leaders_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying])::text[])))
);

CREATE TABLE IF NOT EXISTS cell_schema.cell_status_history (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    cell_id uuid NOT NULL,
    old_status character varying(20),
    new_status character varying(20) NOT NULL,
    changed_by uuid,
    changed_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    reason character varying(500),
    CONSTRAINT cell_status_history_pkey PRIMARY KEY (id),
    CONSTRAINT cell_status_history_cell_id_fkey FOREIGN KEY (cell_id) REFERENCES cell_schema.cells(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_cells_status ON cell_schema.cells USING btree (status);
CREATE INDEX IF NOT EXISTS idx_cells_accepting_members ON cell_schema.cells USING btree (accepting_members);
CREATE INDEX IF NOT EXISTS idx_cell_schedules_cell ON cell_schema.cell_schedules USING btree (cell_id);
CREATE INDEX IF NOT EXISTS idx_cell_leaders_cell ON cell_schema.cell_leaders USING btree (cell_id);
CREATE INDEX IF NOT EXISTS idx_cell_leaders_user ON cell_schema.cell_leaders USING btree (user_id);
CREATE INDEX IF NOT EXISTS idx_cell_status_history_cell ON cell_schema.cell_status_history USING btree (cell_id, changed_at DESC);
