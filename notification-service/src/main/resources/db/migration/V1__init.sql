CREATE SCHEMA IF NOT EXISTS notification_schema;

CREATE TABLE IF NOT EXISTS notification_schema.notifications (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid,
    title character varying(255) NOT NULL,
    message character varying(1000) NOT NULL,
    channel character varying(30) DEFAULT 'IN_APP'::character varying NOT NULL,
    event_type character varying(100) NOT NULL,
    reference_id uuid,
    status character varying(20) DEFAULT 'UNREAD'::character varying NOT NULL,
    read_at timestamp without time zone,
    created_at timestamp without time zone NOT NULL,
    CONSTRAINT notifications_pkey PRIMARY KEY (id),
    CONSTRAINT chk_notifications_status CHECK (((status)::text = ANY ((ARRAY['UNREAD'::character varying, 'READ'::character varying])::text[])))
);

CREATE INDEX IF NOT EXISTS idx_notifications_user_created
    ON notification_schema.notifications (user_id, created_at DESC);

CREATE TABLE IF NOT EXISTS notification_schema.notification_deliveries (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    notification_id uuid NOT NULL,
    channel character varying(30) NOT NULL,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    attempt_count integer DEFAULT 1 NOT NULL,
    last_error character varying(500),
    delivered_at timestamp without time zone,
    created_at timestamp without time zone NOT NULL,
    CONSTRAINT notification_deliveries_pkey PRIMARY KEY (id),
    CONSTRAINT notification_deliveries_notification_id_fkey FOREIGN KEY (notification_id)
        REFERENCES notification_schema.notifications(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS notification_schema.notification_templates (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    template_key character varying(100) NOT NULL,
    subject_template character varying(255) NOT NULL,
    body_template character varying(2000) NOT NULL,
    channel character varying(30) DEFAULT 'IN_APP'::character varying NOT NULL,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT notification_templates_pkey PRIMARY KEY (id),
    CONSTRAINT uq_notification_templates_key UNIQUE (template_key)
);

INSERT INTO notification_schema.notification_templates (template_key, subject_template, body_template, channel)
VALUES
    ('MembershipRequestedEvent', 'Membership Request Submitted', 'Your request to join the cell has been submitted and is pending review.', 'IN_APP'),
    ('MembershipApprovedEvent', 'Membership Approved', 'Your cell membership request has been approved. Welcome!', 'IN_APP'),
    ('MembershipRejectedEvent', 'Membership Request Rejected', 'Your cell membership request was not approved.', 'IN_APP'),
    ('MembershipCancelledEvent', 'Membership Request Cancelled', 'Your pending cell membership request was cancelled.', 'IN_APP'),
    ('MembershipTransferredEvent', 'Cell Membership Transferred', 'Your cell membership has been transferred to your new cell.', 'IN_APP'),
    ('MembershipEndedEvent', 'Cell Membership Ended', 'Your cell membership has been ended.', 'IN_APP')
ON CONFLICT (template_key) DO NOTHING;
