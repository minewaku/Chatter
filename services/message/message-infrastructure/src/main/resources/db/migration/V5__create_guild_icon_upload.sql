-- The guild icon ledger (spec 015 research R18), the upload ledger of profile with the ticket rule of research R5.
-- One row per icon key that was authorized or retired; the key is guilds/{guild_id}/icon/{image_id}. There is no
-- foreign key to guild on purpose: the rows of a deleted guild stay so its files are still swept.

CREATE TABLE guild_icon_upload (
    image_id         uuid PRIMARY KEY,
    guild_id         bigint      NOT NULL,
    -- set while the ticket can still be committed; null once the row only waits for the sweeper
    expires_at       timestamptz NULL,
    -- expires_at + grace from the ticket, never changed; no row is due before it. Null only for a row written when the
    -- key had none left, which means its ticket was closed
    ticket_closed_at timestamptz NULL,
    delete_after     timestamptz NOT NULL,
    created_at       timestamptz NOT NULL,
    CHECK (ticket_closed_at IS NULL OR delete_after >= ticket_closed_at)
);

-- committing one ticket discards the guild's other pending tickets
CREATE INDEX guild_icon_upload_pending_idx ON guild_icon_upload (guild_id) WHERE expires_at IS NOT NULL;

-- the sweeper reads the oldest due row first
CREATE INDEX guild_icon_upload_due_idx ON guild_icon_upload (delete_after);
