-- Guild announcements (spec 015 research R16, R17). A row is inserted and deleted again in the transaction of the
-- change, so the table stays empty at rest; the change-capture relay (Debezium, connector message-outbox) reads the
-- insert from the change log and publishes it to message.guild.v1, keyed by guild id. Same shape as identity-access.

CREATE TABLE outbox (
    id             uuid PRIMARY KEY,
    aggregate_type text        NOT NULL,
    aggregate_id   text        NOT NULL,
    event_type     text        NOT NULL,
    payload        jsonb       NOT NULL,
    occurred_at    timestamptz NOT NULL
);

-- the relay's heartbeat updates this one-row table so its replication slot keeps advancing while nothing is announced
CREATE TABLE relay_heartbeat (
    id      integer PRIMARY KEY,
    beat_at timestamptz NOT NULL
);

INSERT INTO relay_heartbeat (id, beat_at) VALUES (1, now());
