#!/usr/bin/env bash
set -euo pipefail

# kafka-topics only exists inside the broker container; when run from the host, hand over to it.
if ! command -v kafka-topics >/dev/null 2>&1; then
  exec docker exec -i kafka-chatter bash /opt/kafka/scripts/create-topics.sh
fi

BROKER="kafka-chatter:9092"
REPLICATION_FACTOR=1

create_topic() {
  local topic="$1"
  local partitions="${2:-3}"
  shift 2 || true

  kafka-topics \
    --create \
    --bootstrap-server "$BROKER" \
    --replication-factor "$REPLICATION_FACTOR" \
    --partitions "$partitions" \
    --topic "$topic" \
    --if-not-exists \
    "$@"
}

# Identity Access: account-deleted events (one topic per kind of record, see specs/013-account-deleted-outbox)
create_topic "identityaccess.user.v1" 3
create_topic "identityaccess.user.v1.profile.dlt" 3
# written by the CDC relay's heartbeat so its replication slot keeps advancing while no announcements arrive
create_topic "__debezium-heartbeat.identityaccess" 1 --config cleanup.policy=delete --config retention.ms=3600000

# Message: created, edited and deleted messages keyed by channel id, typing keyed by channel id and presence keyed by
# user id, for the realtime fan-out
create_topic "message.message.v1" 6
# Message: guild, channel and membership changes from the outbox (CDC relay), keyed by guild id
create_topic "message.guild.v1" 6
create_topic "__debezium-heartbeat.message" 1 --config cleanup.policy=delete --config retention.ms=3600000

# Message (legacy service)
create_topic "dev.internal.event.message.outbox" 3
create_topic "dev.internal.event.message.dlq" 3
create_topic "dev.private.event.message.file.guildIconFileStorageUploaded" 3
create_topic "dev.private.event.message.file.attachmentFileStorageUploaded" 3
create_topic "dev.private.event.socket.message.guild" 3
create_topic "dev.private.event.socket.message.channel" 3