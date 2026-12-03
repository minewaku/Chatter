-- The upload ledger (spec 015 research R4, R5): one row per stored attachment that no message is known to reference.
-- A file a message holds has no row. Every state change is one conditional statement.

CREATE TABLE attachment_upload (
    attachment_id uuid PRIMARY KEY,
    channel_id    bigint      NOT NULL,
    owner_id      bigint      NOT NULL,
    state         text        NOT NULL CHECK (state IN ('PENDING', 'UPLOADED', 'CLAIMED', 'RELEASING', 'DISCARDED')),
    file_name     text        NOT NULL,
    content_type  text        NOT NULL,
    size          bigint      NOT NULL CHECK (size > 0),
    width         integer     NULL,
    height        integer     NULL,
    -- set exactly for CLAIMED and RELEASING
    message_id    bigint      NULL,
    -- set exactly for PENDING (end of the ticket) and UPLOADED (last moment to send it)
    expires_at    timestamptz NULL,
    delete_after  timestamptz NOT NULL,
    -- when nothing can arrive through the ticket any more (its end plus the grace); never changes. A signed upload
    -- address cannot be revoked, so no row is due, and none is removed, before it. NULL only for a RELEASING row
    -- inserted after the first row was long gone, when the ticket is known to be closed.
    ticket_closed_at timestamptz NULL,
    created_at    timestamptz NOT NULL,
    CHECK ((state IN ('CLAIMED', 'RELEASING')) = (message_id IS NOT NULL)),
    CHECK ((state IN ('PENDING', 'UPLOADED')) = (expires_at IS NOT NULL)),
    CHECK ((width IS NULL) = (height IS NULL)),
    CHECK (state = 'RELEASING' OR ticket_closed_at IS NOT NULL),
    CHECK (ticket_closed_at IS NULL OR delete_after >= ticket_closed_at)
);

-- the sweeper reads the oldest due row first
CREATE INDEX attachment_upload_due_idx ON attachment_upload (delete_after);

-- a deleted channel drops all its rows
CREATE INDEX attachment_upload_channel_idx ON attachment_upload (channel_id);

-- Deleted channels whose files and messages are still to be removed. Written in the transaction that deletes the
-- channel; due one grace period later, so sends already under way finish first.
CREATE TABLE channel_purge (
    channel_id         bigint PRIMARY KEY,
    channel_created_at timestamptz NOT NULL,
    delete_after       timestamptz NOT NULL,
    created_at         timestamptz NOT NULL
);

CREATE INDEX channel_purge_due_idx ON channel_purge (delete_after);
