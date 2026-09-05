-- Explicit ON DELETE behaviour for every intra-schema FK in identity_schema.
--
-- auth_sessions.user_id, role_permissions.*, user_roles.*: CASCADE. Sessions are ephemeral auth
-- state with zero independent value once their user is gone. role_permissions and user_roles are
-- pure junction tables for their respective many-to-many relationships — a grant/assignment row
-- has no meaning once either side is gone, the standard junction-table pattern.

ALTER TABLE identity_schema.auth_sessions
    DROP CONSTRAINT auth_sessions_user_id_fkey,
    ADD CONSTRAINT auth_sessions_user_id_fkey
        FOREIGN KEY (user_id) REFERENCES identity_schema.users(id) ON DELETE CASCADE;

ALTER TABLE identity_schema.role_permissions
    DROP CONSTRAINT role_permissions_permission_id_fkey,
    ADD CONSTRAINT role_permissions_permission_id_fkey
        FOREIGN KEY (permission_id) REFERENCES identity_schema.permissions(id) ON DELETE CASCADE;

ALTER TABLE identity_schema.role_permissions
    DROP CONSTRAINT role_permissions_role_id_fkey,
    ADD CONSTRAINT role_permissions_role_id_fkey
        FOREIGN KEY (role_id) REFERENCES identity_schema.roles(id) ON DELETE CASCADE;

ALTER TABLE identity_schema.user_roles
    DROP CONSTRAINT user_roles_role_id_fkey,
    ADD CONSTRAINT user_roles_role_id_fkey
        FOREIGN KEY (role_id) REFERENCES identity_schema.roles(id) ON DELETE CASCADE;

ALTER TABLE identity_schema.user_roles
    DROP CONSTRAINT user_roles_user_id_fkey,
    ADD CONSTRAINT user_roles_user_id_fkey
        FOREIGN KEY (user_id) REFERENCES identity_schema.users(id) ON DELETE CASCADE;
