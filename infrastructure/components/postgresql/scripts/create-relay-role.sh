#!/usr/bin/env bash
# Creates the database role and the publication that a service's CDC relay (Debezium) uses.
#
#   create-relay-role.sh [identity-access|message]      (default: identity-access)
#
# Run it by hand against the live database, after the service has started once so its migrations ran.
# Safe to run again: a second run changes nothing and exits 0. The password is never printed.
set -euo pipefail

SERVICE="${1:-identity-access}"
case "$SERVICE" in
  identity-access) SCHEMA=identity_access; PUBLICATION=identity_access_outbox; CREDENTIALS=IDENTITYACCESS_DEBEZIUM ;;
  message)         SCHEMA=message;         PUBLICATION=message_outbox;         CREDENTIALS=MESSAGE_DEBEZIUM ;;
  *) echo "create-relay-role: unknown service '$SERVICE' (identity-access or message)" >&2; exit 2 ;;
esac

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPONENT="$(cd "$HERE/.." && pwd)"
# shellcheck source=../../../shared/scripts/relay-env.sh
source "$HERE/../../../shared/scripts/relay-env.sh"

CONTAINER="${POSTGRES_CONTAINER:-postgresql-chatter}"

env_value() {
  # first match of KEY=VALUE in the component's .env, empty if the file or key is missing
  [[ -f $COMPONENT/.env ]] || return 0
  grep -E "^$1=" "$COMPONENT/.env" | tail -n 1 | cut -d= -f2- | tr -d '\r' || true
}
ADMIN_USER="${POSTGRES_USER:-$(env_value POSTGRES_USER)}"
ADMIN_DB="${POSTGRES_DB:-$(env_value POSTGRES_DB)}"
ADMIN_USER="${ADMIN_USER:-admin}"
ADMIN_DB="${ADMIN_DB:-chatter}"

fail() { echo "create-relay-role: $*" >&2; exit 1; }

# RELAY_USER / RELAY_PASS are handed to psql through the container environment so they never show in a process list.
_user_var="${CREDENTIALS}_USERNAME" _pass_var="${CREDENTIALS}_PASSWORD"
export RELAY_USER="${!_user_var}" RELAY_PASS="${!_pass_var}" RELAY_SCHEMA="$SCHEMA" RELAY_PUBLICATION="$PUBLICATION"
unset _user_var _pass_var
psql_admin() { docker exec -i -e RELAY_USER -e RELAY_PASS -e RELAY_SCHEMA -e RELAY_PUBLICATION "$CONTAINER" psql -X -q -t -A -v ON_ERROR_STOP=1 -U "$ADMIN_USER" -d "$ADMIN_DB" "$@"; }

[[ $(docker inspect -f '{{.State.Running}}' "$CONTAINER" 2>/dev/null || true) == true ]] \
  || fail "container $CONTAINER is not running"
[[ $(psql_admin -c 'SHOW wal_level') == logical ]] \
  || fail "wal_level is not 'logical'. Restart the Postgres stack with the compose file of this repo (see the README)"
[[ $(psql_admin -c "SELECT to_regclass('$SCHEMA.outbox') IS NOT NULL AND to_regclass('$SCHEMA.relay_heartbeat') IS NOT NULL") == t ]] \
  || fail "table $SCHEMA.outbox or $SCHEMA.relay_heartbeat does not exist. Start $SERVICE once so its migrations run, then re-run this script"

psql_admin <<'SQL' >/dev/null
\getenv relay_user RELAY_USER
\getenv relay_pass RELAY_PASS
\getenv relay_schema RELAY_SCHEMA
\getenv relay_publication RELAY_PUBLICATION

SELECT format('CREATE ROLE %I LOGIN REPLICATION PASSWORD %L', :'relay_user', :'relay_pass')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = :'relay_user') \gexec
SELECT format('ALTER ROLE %I LOGIN REPLICATION PASSWORD %L', :'relay_user', :'relay_pass')
WHERE EXISTS (SELECT FROM pg_roles WHERE rolname = :'relay_user') \gexec

SELECT format('GRANT CONNECT ON DATABASE %I TO %I', current_database(), :'relay_user') \gexec
SELECT format('GRANT USAGE ON SCHEMA %I TO %I', :'relay_schema', :'relay_user') \gexec
SELECT format('GRANT SELECT ON %I.outbox TO %I', :'relay_schema', :'relay_user') \gexec
-- the relay's heartbeat statement updates this one-row table so its replication slot keeps advancing
SELECT format('GRANT SELECT, UPDATE ON %I.relay_heartbeat TO %I', :'relay_schema', :'relay_user') \gexec

SELECT format('CREATE PUBLICATION %I FOR TABLE %I.outbox, %I.relay_heartbeat',
              :'relay_publication', :'relay_schema', :'relay_schema')
WHERE NOT EXISTS (SELECT FROM pg_publication WHERE pubname = :'relay_publication') \gexec
SELECT format('ALTER PUBLICATION %I SET TABLE %I.outbox, %I.relay_heartbeat',
              :'relay_publication', :'relay_schema', :'relay_schema')
WHERE EXISTS (SELECT FROM pg_publication WHERE pubname = :'relay_publication') \gexec
SQL

echo "create-relay-role: role '$RELAY_USER' (LOGIN REPLICATION) and publication $PUBLICATION are ready:"
psql_admin -c "SELECT '  publication ' || pubname || ' -> ' || schemaname || '.' || tablename FROM pg_publication_tables WHERE pubname = '$PUBLICATION'"
