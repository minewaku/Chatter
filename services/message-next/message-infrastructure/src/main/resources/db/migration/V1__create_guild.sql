-- The guild context: guilds, their channels, members and invites. Ids come from the service; lengths are checked by the
-- core value objects, the CHECKs below only stop a bug from storing megabytes.

CREATE TABLE guild (
    id            bigint PRIMARY KEY,
    owner_id      bigint      NOT NULL,
    name          text        NOT NULL CHECK (char_length(name) BETWEEN 1 AND 1024),
    description   text        NOT NULL DEFAULT '' CHECK (char_length(description) <= 4096),
    icon_image_id uuid        NULL,
    created_at    timestamptz NOT NULL
);

CREATE INDEX guild_owner_idx ON guild (owner_id);

CREATE TABLE channel (
    id         bigint PRIMARY KEY,
    guild_id   bigint      NOT NULL REFERENCES guild (id) ON DELETE CASCADE,
    name       text        NOT NULL CHECK (char_length(name) BETWEEN 1 AND 1024),
    topic      text        NOT NULL DEFAULT '' CHECK (char_length(topic) <= 4096),
    created_at timestamptz NOT NULL
);

CREATE INDEX channel_guild_idx ON channel (guild_id);

-- being a member of the guild is what allows reading and posting in its channels
CREATE TABLE member (
    guild_id  bigint      NOT NULL REFERENCES guild (id) ON DELETE CASCADE,
    user_id   bigint      NOT NULL,
    joined_at timestamptz NOT NULL,
    PRIMARY KEY (guild_id, user_id)
);

-- "my guilds"
CREATE INDEX member_user_idx ON member (user_id);

-- max_uses and expires_at are null for an invite without that limit
CREATE TABLE invite (
    code       text PRIMARY KEY CHECK (char_length(code) = 8),
    guild_id   bigint      NOT NULL REFERENCES guild (id) ON DELETE CASCADE,
    inviter_id bigint      NOT NULL,
    max_uses   integer     NULL CHECK (max_uses > 0),
    uses       integer     NOT NULL DEFAULT 0 CHECK (uses >= 0),
    expires_at timestamptz NULL,
    created_at timestamptz NOT NULL,
    CHECK (max_uses IS NULL OR uses <= max_uses)
);

CREATE INDEX invite_guild_idx ON invite (guild_id);
