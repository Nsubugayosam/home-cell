CREATE SCHEMA IF NOT EXISTS matching_schema;

-- Event-sourced local projection of cell + membership data (Doc 11 §34-36, MCAES §5).
-- Populated exclusively from church.cell.events and church.membership.events.
CREATE TABLE IF NOT EXISTS matching_schema.cell_search_projection (
    cell_id uuid NOT NULL,
    cell_name character varying(255) NOT NULL,
    latitude numeric(9,6),
    longitude numeric(9,6),
    location_type character varying(20) DEFAULT 'PRIVATE'::character varying NOT NULL,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    accepting_members boolean DEFAULT true NOT NULL,
    capacity integer NOT NULL,
    current_member_count integer DEFAULT 0 NOT NULL,
    meeting_day character varying(10),
    meeting_start_time time without time zone,
    meeting_end_time time without time zone,
    updated_at timestamp without time zone NOT NULL,
    CONSTRAINT cell_search_projection_pkey PRIMARY KEY (cell_id)
);

CREATE INDEX IF NOT EXISTS idx_cell_proj_eligibility
    ON matching_schema.cell_search_projection (status, accepting_members);

CREATE TABLE IF NOT EXISTS matching_schema.matching_configuration (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    config_version character varying(20) NOT NULL,
    initial_radius_km double precision DEFAULT 5.0 NOT NULL,
    expansion_radius_km double precision DEFAULT 10.0 NOT NULL,
    max_radius_km double precision DEFAULT 20.0 NOT NULL,
    top_n integer DEFAULT 3 NOT NULL,
    distance_weight double precision DEFAULT 0.70 NOT NULL,
    day_weight double precision DEFAULT 0.15 NOT NULL,
    time_weight double precision DEFAULT 0.10 NOT NULL,
    capacity_weight double precision DEFAULT 0.05 NOT NULL,
    active boolean DEFAULT true NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT matching_configuration_pkey PRIMARY KEY (id)
);

INSERT INTO matching_schema.matching_configuration (
    config_version, initial_radius_km, expansion_radius_km, max_radius_km, top_n,
    distance_weight, day_weight, time_weight, capacity_weight, active
) VALUES (
    '1.0', 5.0, 10.0, 20.0, 3, 0.70, 0.15, 0.10, 0.05, true
);
