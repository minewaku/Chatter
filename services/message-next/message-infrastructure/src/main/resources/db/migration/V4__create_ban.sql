-- Bans (spec 015 research R14): a banned user cannot join by invite. A ban also exists for a user who never was a
-- member, so it stops a first join too. Deleting the guild deletes its bans.

CREATE TABLE ban (
    guild_id  bigint      NOT NULL REFERENCES guild (id) ON DELETE CASCADE,
    user_id   bigint      NOT NULL,
    banned_by bigint      NOT NULL,
    reason    text        NULL CHECK (char_length(reason) <= 2048),
    banned_at timestamptz NOT NULL,
    PRIMARY KEY (guild_id, user_id)
);
