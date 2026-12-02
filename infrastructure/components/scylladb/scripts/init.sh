#!/usr/bin/env bash
# Creates the login account and the keyspace of the message service. Run it once after the first start, from any
# folder. Safe to run again: a second run changes nothing (the password is updated to the one in .env).
# The built-in superuser cassandra/cassandra is used only while the account from .env does not work yet.
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPONENT="$(cd "$HERE/.." && pwd)"
CONTAINER="${SCYLLA_CONTAINER:-message-scylladb-chatter}"

fail() { echo "scylladb init: $*" >&2; exit 1; }
env_value() {
  [[ -f $COMPONENT/.env ]] || return 0
  grep -E "^$1=" "$COMPONENT/.env" | tail -n 1 | cut -d= -f2- | tr -d '\r' || true
}
USERNAME="${SCYLLA_USERNAME:-$(env_value SCYLLA_USERNAME)}"
PASSWORD="${SCYLLA_PASSWORD:-$(env_value SCYLLA_PASSWORD)}"
KEYSPACE="${SCYLLA_KEYSPACE:-$(env_value SCYLLA_KEYSPACE)}"
KEYSPACE="${KEYSPACE:-message}"
[[ -n $USERNAME && -n $PASSWORD ]] || fail "set SCYLLA_USERNAME and SCYLLA_PASSWORD in $COMPONENT/.env"
[[ $USERNAME =~ ^[a-z_][a-z0-9_]*$ ]] || fail "SCYLLA_USERNAME must be lower case letters, digits and _"
[[ $KEYSPACE =~ ^[a-z_][a-z0-9_]*$ ]] || fail "SCYLLA_KEYSPACE must be lower case letters, digits and _"
[[ $PASSWORD != *"'"* ]] || fail "SCYLLA_PASSWORD must not contain a single quote"
[[ $(docker inspect -f '{{.State.Running}}' "$CONTAINER" 2>/dev/null || true) == true ]] \
  || fail "container $CONTAINER is not running"

can_login() { docker exec "$CONTAINER" cqlsh -u "$1" -p "$2" -e "SELECT now() FROM system.local" >/dev/null 2>&1; }

echo "scylladb init: waiting for CQL"
for _ in $(seq 1 60); do
  if can_login "$USERNAME" "$PASSWORD" || can_login cassandra cassandra; then break; fi
  sleep 3
done

if can_login "$USERNAME" "$PASSWORD"; then
  ADMIN_USER="$USERNAME" ADMIN_PASS="$PASSWORD"
elif can_login cassandra cassandra; then
  ADMIN_USER=cassandra ADMIN_PASS=cassandra
else
  fail "cannot log in with the account from .env nor with the built-in superuser"
fi

docker exec -i "$CONTAINER" cqlsh -u "$ADMIN_USER" -p "$ADMIN_PASS" >/dev/null <<CQL
CREATE ROLE IF NOT EXISTS $USERNAME WITH PASSWORD = '$PASSWORD' AND LOGIN = true AND SUPERUSER = true;
ALTER ROLE $USERNAME WITH PASSWORD = '$PASSWORD';
CREATE KEYSPACE IF NOT EXISTS $KEYSPACE
  WITH replication = {'class': 'NetworkTopologyStrategy', 'replication_factor': 1}
  AND tablets = {'enabled': false};
CQL

can_login "$USERNAME" "$PASSWORD" || fail "the account $USERNAME was not created"
echo "scylladb init: account '$USERNAME' and keyspace '$KEYSPACE' are ready"
