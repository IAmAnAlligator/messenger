-- Consolidated initial schema.
-- Replace the old V1..Vn migrations with this file only for a fresh database.
-- Do not apply this as a new migration to a database that already ran the old migrations.

CREATE TABLE users (
    id UUID PRIMARY KEY,
    handle VARCHAR(7) NOT NULL,
    username VARCHAR(100) NOT NULL,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(50) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_users_handle UNIQUE (handle)
);

CREATE INDEX idx_users_username ON users (username);
CREATE UNIQUE INDEX uk_users_email_lower ON users (LOWER(email));

CREATE TABLE chats (
    id UUID PRIMARY KEY,
    name VARCHAR(100),
    type VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    last_message_at TIMESTAMPTZ,
    private_key VARCHAR(73) UNIQUE,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE chat_members (
    id UUID PRIMARY KEY,
    chat_id UUID NOT NULL,
    user_id UUID NOT NULL,
    role VARCHAR(20) NOT NULL,
    joined_at TIMESTAMPTZ NOT NULL,
    last_read_message_id UUID,
    CONSTRAINT fk_chat_members_chat
        FOREIGN KEY (chat_id) REFERENCES chats(id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_members_user
        FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT uk_chat_members_chat_user UNIQUE (chat_id, user_id)
);

CREATE INDEX idx_chat_members_chat_id ON chat_members(chat_id);
CREATE INDEX idx_chat_members_user_id ON chat_members(user_id);

CREATE TABLE file_attachments (
    id UUID PRIMARY KEY,
    original_file_name VARCHAR(255) NOT NULL,
    storage_file_name VARCHAR(255) NOT NULL UNIQUE,
    content_type VARCHAR(100) NOT NULL,
    size BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    thumbnail_content_type VARCHAR(100)
);

CREATE TABLE messages (
    id UUID PRIMARY KEY,
    chat_id UUID NOT NULL,
    sender_id UUID NOT NULL,
    encrypted_content TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    type VARCHAR(20) NOT NULL,
    file_attachment_id UUID,
    CONSTRAINT fk_messages_chat
        FOREIGN KEY (chat_id) REFERENCES chats(id) ON DELETE CASCADE,
    CONSTRAINT fk_messages_sender
        FOREIGN KEY (sender_id) REFERENCES users(id),
    CONSTRAINT fk_messages_file_attachment
        FOREIGN KEY (file_attachment_id) REFERENCES file_attachments(id),
    CONSTRAINT chk_messages_type CHECK (type IN ('TEXT', 'FILE')),
    CONSTRAINT chk_messages_type_content CHECK (
        (type = 'TEXT' AND encrypted_content IS NOT NULL AND file_attachment_id IS NULL)
        OR
        (type = 'FILE' AND encrypted_content IS NULL AND file_attachment_id IS NOT NULL)
    )
);

CREATE UNIQUE INDEX uk_messages_file_attachment
    ON messages(file_attachment_id) WHERE file_attachment_id IS NOT NULL;
CREATE INDEX idx_messages_chat_created_id
    ON messages(chat_id, created_at DESC, id DESC);
CREATE INDEX idx_messages_file_attachment_id ON messages(file_attachment_id);

ALTER TABLE chat_members
    ADD CONSTRAINT fk_chat_members_last_read_message
    FOREIGN KEY (last_read_message_id) REFERENCES messages(id) ON DELETE SET NULL;

CREATE TABLE processed_events (
    event_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    topic VARCHAR(255) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    aggregate_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_outbox_events_attempt_count CHECK (attempt_count >= 0)
);

CREATE INDEX idx_outbox_status_id ON outbox_events(status, id);
CREATE INDEX idx_outbox_created_at ON outbox_events(created_at);
CREATE INDEX idx_outbox_topic ON outbox_events(topic);
CREATE INDEX idx_outbox_events_status_next_attempt
    ON outbox_events(status, next_attempt_at, id);

CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL,
    user_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    replaced_by_token_id UUID,
    CONSTRAINT fk_refresh_tokens_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_refresh_tokens_replaced_by
        FOREIGN KEY (replaced_by_token_id) REFERENCES refresh_tokens(id),
    CONSTRAINT chk_refresh_tokens_expiration CHECK (expires_at > created_at)
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens(user_id);
CREATE INDEX idx_refresh_tokens_session_id ON refresh_tokens(session_id);
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens(expires_at);

CREATE TABLE processed_notification_events (
    event_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE web_push_subscriptions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    endpoint TEXT NOT NULL,
    p256dh VARCHAR(255) NOT NULL,
    auth VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    last_used_at TIMESTAMPTZ,
    CONSTRAINT fk_web_push_subscriptions_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT uk_web_push_subscriptions_endpoint UNIQUE (endpoint)
);

CREATE INDEX idx_web_push_subscriptions_user_id ON web_push_subscriptions(user_id);

CREATE TABLE user_notification_settings (
    user_id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    web_push_private_chats_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    web_push_group_chats_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    email_private_chats_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    email_group_chats_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_user_notification_settings_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE notification_outbox (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL,
    message_id UUID NOT NULL,
    chat_id UUID NOT NULL,
    recipient_user_id UUID NOT NULL,
    sender_user_id UUID NOT NULL,
    sender_username VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'NEW',
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sent_at TIMESTAMPTZ,
    last_error TEXT,
    channel VARCHAR(20) NOT NULL DEFAULT 'WEB_PUSH',
    chat_type VARCHAR(20),
    chat_name VARCHAR(255),
    CONSTRAINT uq_notification_outbox_event_recipient_channel
        UNIQUE (event_id, recipient_user_id, channel),
    CONSTRAINT chk_notification_outbox_status
        CHECK (status IN ('NEW', 'PROCESSING', 'SENT', 'SKIPPED', 'RETRY', 'DEAD')),
    CONSTRAINT chk_notification_outbox_attempts CHECK (attempts >= 0),
    CONSTRAINT chk_notification_outbox_channel CHECK (channel IN ('WEB_PUSH', 'EMAIL'))
);

CREATE INDEX idx_notification_outbox_pending
    ON notification_outbox(next_attempt_at, created_at)
    WHERE status IN ('NEW', 'RETRY');

CREATE INDEX idx_notification_outbox_expired_lock
    ON notification_outbox(locked_until)
    WHERE status = 'PROCESSING';
