# Vault Bootstrap

Start a local Vault, initialise it on first run, and unseal it.

> Run from anywhere inside the repository.

## One command

```bash
infrastructure/components/vault/scripts/start.sh
```

It will:

1. Start the `vault-chatter` container and wait until it answers.
2. On first run, run `vault operator init -key-shares=1 -key-threshold=1` and save the unseal key and root token to `infrastructure/components/vault/.vault-init` (mode 600, gitignored).
3. Unseal Vault if it is sealed and check that the token works.

Add `--configure` to also push the secrets from `.env` ([configure secrets](configure-secrets.md)).

`.vault-init` is the one place the unseal key and root token are kept; do not copy them into `.env`. The scripts take
`VAULT_UNSEAL_KEY` and `VAULT_TOKEN` from the shell environment first, then `.vault-init` (from a git worktree: the main
checkout's), then `.env`. Services do not read `.vault-init`: put the token in each service's `VAULT_TOKEN`.

## Use the CLI yourself

```bash
export VAULT_ADDR=http://127.0.0.1:8200
export VAULT_TOKEN=$(sed -n 's/^VAULT_TOKEN=//p' infrastructure/components/vault/.vault-init)
```

If the `vault` binary is not installed: `docker exec -i -e VAULT_TOKEN vault-chatter vault <command>`.

## Troubleshooting

| Symptom | Fix |
|---------|-----|
| `Vault is not initialised but .vault-init exists` | `data/` was deleted but `.vault-init` was not; see [reset](reset.md). |
| `Vault is sealed and VAULT_UNSEAL_KEY is not set` | Restore `.vault-init`, or export `VAULT_UNSEAL_KEY`. |
| `Vault did not become reachable` | `docker logs vault-chatter`; check that port 8200 is free. |

## Next

[Configure service secrets](configure-secrets.md).
