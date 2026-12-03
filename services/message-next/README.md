# message-next

The rebuild of the message service (spec [015](../../specs/015-message-next-rebuild/)). It will replace
`services/message` by a directory rename: artifacts, packages and the application name are already the final ones.

## Run

Infrastructure runs from the main checkout (`infrastructure/components/*`): PostgreSQL, Redis, Vault, Kafka and the
message ScyllaDB (`infrastructure/components/scylladb`, then its `scripts/init.sh`).

Create `.env` here (gitignored):

```properties
MESSAGE_SCYLLA_USERNAME=<SCYLLA_USERNAME from infrastructure/components/scylladb/.env>
MESSAGE_SCYLLA_PASSWORD=<SCYLLA_PASSWORD from the same file>
VAULT_TOKEN=<VAULT_TOKEN from infrastructure/components/vault/.vault-init>
```

Then:

```bash
./mvnw -DskipTests package
java -jar message-start/target/message-start-0.0.1-SNAPSHOT.jar
```

The service listens on 5004. Flyway creates the Postgres schema `message`; the service creates its Scylla tables at
start-up. Every running instance needs its own `MESSAGE_WORKER_ID` (0–1023).

## Layout

- `message-core`: models, use cases and ports; two contexts, `guild` and `message` (research R1)
- `message-infrastructure`: adapters (`adapter/outbound/<capability>/<role>/<technology>`), security, policies
- `message-presentation`: REST controllers, error mapping, schedulers
- `message-start`: application, configuration, Vault key loading

HTTP routes: [contracts-http.md](../../specs/015-message-next-rebuild/contracts-http.md).
