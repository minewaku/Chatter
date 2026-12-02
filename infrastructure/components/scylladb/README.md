# ScyllaDB (message)

One ScyllaDB node that stores the messages of the message service. Owned by that service alone, so its host port follows
the service port: 9042 + (5004 - 5000) = 9046.

- Image: `scylladb/scylla:6.2`, developer mode, one shard, 1 GB of memory
- Container: `message-scylladb-chatter`
- Host port: `9046` (override with `SCYLLA_PORT`); `9042` inside `chatter-net`
- Network: `chatter-net`
- Logins are required (`PasswordAuthenticator`). The account comes from `.env` (gitignored; copy `.env.example`)
- Data: `./data`

## Start

Run from this folder, after `cp .env.example .env` and filling it in:

```bash
docker compose -p scylladb_chatter -f docker-compose.yml up -d
./scripts/init.sh
```

`init.sh` waits for the node, then creates the account from `.env` (a superuser) and the keyspace (`message` by
default). The service creates its own tables at start-up.

Then copy the account into:

- the `.env` of the message service: `MESSAGE_SCYLLA_USERNAME` / `MESSAGE_SCYLLA_PASSWORD`
- [`../vault/.env`](../vault/README.md): `MESSAGE_SCYLLA_VAULT_USERNAME` / `MESSAGE_SCYLLA_VAULT_PASSWORD`, if Vault
  should hand out dynamic roles

## Connect

```bash
docker exec -it message-scylladb-chatter cqlsh -u "$SCYLLA_USERNAME" -p "$SCYLLA_PASSWORD"
```

## Stop

```bash
docker compose -p scylladb_chatter -f docker-compose.yml down
```

To wipe data, see [docs/runbooks/reset.md](docs/runbooks/reset.md).
