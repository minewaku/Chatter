# NNN: <title>

**Service(s)**: <one service, or list them if the change crosses services>
**Status**: In progress | Merged (then move this folder to `archive/`)

## Goal

<Two or three sentences: what changes for the user or the caller, and why now.>

## Decisions

<Only what is not obvious from the code. One line each, with the reason.>

- <decision>: <why>

## Out of scope

- <what this change deliberately does not do>

## Acceptance

<Checkable statements. Each one should map to a test or a manual check.>

- [ ] <given / when / then, or an HTTP call and its expected answer>

## Tasks

<Ordered. Each task stays inside one service, names its files when known, and says how it is verified. A task written
this way can be handed to a subagent as is.>

- [ ] T1 <service>: <change>. Verify: `./mvnw test -Dtest=<TestClass>` in `services/<service>`
- [ ] T2 ...

## Docs to update

- [ ] `services/<service>/README.md` if behavior, events or configuration changed
