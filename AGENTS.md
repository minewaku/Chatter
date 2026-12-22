# Repository Context

This is a multi-service repository.

## Path Awareness

Before working with files:

- Run `git rev-parse --show-toplevel` to identify the repository root.
- Treat the current working directory as the active workspace.
- Do not assume the working directory is the Git root.
- Resolve Git/patch paths relative to the repository root.
- Resolve local build/file commands relative to the current workspace.

## Scope

Only inspect or modify files relevant to the current task.
Do not modify sibling services unless explicitly required.
## Builds

- Each service under `services/` is an independent Maven build with its own wrapper. Run `./mvnw ...` from the
  service folder. Never run a bare `mvn`: on this machine it is a Windows install whose settings break builds under WSL.
- `spring-boot:run -am` fails on the parent pom; package with `./mvnw -DskipTests package` and run the jar.

## Infrastructure

- Shared infrastructure (Docker Compose components, Vault) runs only from the main checkout, which holds the `data/`
  folders, `.env` files and `.vault-init`. From a worktree, use the running infrastructure; never run `docker compose up`
  or the Vault start scripts there.
- Spring services take ports upward from 5000. The frontend uses 5100 (Vite dev server) and 5101 (built app,
  `npm run preview`); Chatter keeps to 5000-5199. Outside traffic goes through the api-gateway.
- identity-access sends real mail through Gmail: start it with no `IDENTITY_ACCESS_MAIL_*` variables on the command.
  Point it at Mailpit only while the frontend e2e tests run, then restart it without them. Never copy those variables
  from a running process.

## Specs and documentation

- The current behavior is defined by the code, the tests, each service's `README.md` and its OpenAPI. Keep the service
  README up to date when behavior, events or configuration change.
- `specs/archive/` is frozen history. Never edit it to match later changes. How new work is planned: `specs/README.md`.

## Delegating to subagents

- Use the `scout` subagent (cheap model) for Maven builds and test runs, searches and summaries, so long logs stay out
  of the main context. It only reads and reports.
- Do design, cross-service contracts (Kafka events, outbox, gateway routes), security code in identity-access and
  hard debugging in the main session.
