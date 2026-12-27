-- A signed upload address cannot be revoked, so no key may be deleted for good before its ticket is closed: a file sent
-- again through a ticket that still works would otherwise be left in storage with no row.

ALTER TABLE pending_upload
    -- expires_at + grace from the ticket, never changed; no row is due before it. Null only for a row written when the
    -- key had none left, which means its ticket was closed, and for rows retired before this column existed
    ADD COLUMN ticket_closed_at timestamptz NULL;

-- an open ticket's sweep time is still its expiry plus the grace
UPDATE pending_upload SET ticket_closed_at = delete_after WHERE expires_at IS NOT NULL;

ALTER TABLE pending_upload
    ADD CONSTRAINT pending_upload_due_after_close_check
        CHECK (ticket_closed_at IS NULL OR delete_after >= ticket_closed_at);
