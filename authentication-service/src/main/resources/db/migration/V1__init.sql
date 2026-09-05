CREATE SCHEMA IF NOT EXISTS identity_schema;

CREATE TABLE IF NOT EXISTS identity_schema.users (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    username character varying(255) NOT NULL,
    email character varying(255) NOT NULL,
    password_hash character varying(255) NOT NULL,
    first_name character varying(255),
    last_name character varying(255),
    other_name character varying(255),
    phone_number character varying(50),
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    locked_until timestamp without time zone,
    password_changed_at timestamp without time zone,
    password_expires_at timestamp without time zone,
    force_password_change boolean DEFAULT true,
    created_at timestamp without time zone NOT NULL,
    updated_at timestamp without time zone,
    created_by uuid,
    updated_by uuid,
    CONSTRAINT chk_users_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'SUSPENDED'::character varying, 'INACTIVE'::character varying, 'LOCKED'::character varying])::text[]))),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT uq_users_username UNIQUE (username),
    CONSTRAINT users_pkey PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS identity_schema.auth_sessions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    refresh_token_hash character varying(64) NOT NULL,
    issued_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    expires_at timestamp without time zone NOT NULL,
    last_used_at timestamp without time zone,
    revoked_at timestamp without time zone,
    revoked_reason character varying(100),
    replaced_by uuid,
    ip_address character varying(64),
    user_agent character varying(512),
    CONSTRAINT auth_sessions_pkey PRIMARY KEY (id),
    CONSTRAINT uq_auth_sessions_token UNIQUE (refresh_token_hash),
    CONSTRAINT auth_sessions_user_id_fkey FOREIGN KEY (user_id) REFERENCES identity_schema.users(id)
);

CREATE TABLE IF NOT EXISTS identity_schema.login_history (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid,
    email character varying(255),
    event_type character varying(40) NOT NULL,
    detail character varying(255),
    ip_address character varying(64),
    user_agent character varying(512),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT login_history_pkey PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS identity_schema.permissions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    resource character varying(255) NOT NULL,
    action character varying(255) NOT NULL,
    description character varying(255),
    created_at timestamp without time zone NOT NULL,
    CONSTRAINT permissions_pkey PRIMARY KEY (id),
    CONSTRAINT uq_permissions_resource_action UNIQUE (resource, action)
);

CREATE TABLE IF NOT EXISTS identity_schema.roles (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    role_name character varying(255) NOT NULL,
    description character varying(255),
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_at timestamp without time zone NOT NULL,
    updated_at timestamp without time zone,
    created_by uuid,
    updated_by uuid,
    CONSTRAINT chk_roles_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying])::text[]))),
    CONSTRAINT roles_pkey PRIMARY KEY (id),
    CONSTRAINT uq_roles_name UNIQUE (role_name)
);

CREATE TABLE IF NOT EXISTS identity_schema.role_permissions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    role_id uuid NOT NULL,
    permission_id uuid NOT NULL,
    assigned_at timestamp without time zone NOT NULL,
    created_by uuid,
    CONSTRAINT role_permissions_pkey PRIMARY KEY (id),
    CONSTRAINT role_permissions_permission_id_fkey FOREIGN KEY (permission_id) REFERENCES identity_schema.permissions(id),
    CONSTRAINT role_permissions_role_id_fkey FOREIGN KEY (role_id) REFERENCES identity_schema.roles(id)
);

CREATE TABLE IF NOT EXISTS identity_schema.user_roles (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    role_id uuid NOT NULL,
    assigned_at timestamp without time zone NOT NULL,
    CONSTRAINT user_roles_pkey PRIMARY KEY (id),
    CONSTRAINT user_roles_role_id_fkey FOREIGN KEY (role_id) REFERENCES identity_schema.roles(id),
    CONSTRAINT user_roles_user_id_fkey FOREIGN KEY (user_id) REFERENCES identity_schema.users(id)
);

CREATE INDEX IF NOT EXISTS idx_auth_sessions_user ON identity_schema.auth_sessions USING btree (user_id);

CREATE INDEX IF NOT EXISTS idx_login_history_email ON identity_schema.login_history USING btree (email, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_login_history_user ON identity_schema.login_history USING btree (user_id, created_at DESC);
