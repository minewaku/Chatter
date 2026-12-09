# Planning changes

## The source of truth is the code, not the specs

What the system does today is described by, in this order:

1. the code and its tests
2. each service's `README.md` (behavior, events it publishes and consumes, run guide)
3. the OpenAPI each service serves at `/v3/api-docs`

`archive/` holds specs 001-015. They record why things were built the way they were at the time. They are
**frozen**: never edit them to match later changes, and don't treat them as a description of the current system.
When something changes, update the code, the tests and the service README.

## How much planning a change gets

| Size | What to write |
|---|---|
| Small: a bug fix, one endpoint, a rename | Nothing. Plan in plan mode and do it |
| Medium: one feature inside one service | One brief from [`_brief-template.md`](_brief-template.md), 50-100 lines |
| Large: a rebuild or a change across services | spec-kit, but only `spec.md` and `tasks.md`; add research or contracts only when a decision needs them |

Name a brief or spec folder `NNN-short-name/` and continue the numbering from the archive (next: **016**). spec-kit
only counts folders directly under `specs/`, so pass the number yourself: `create-new-feature.sh --number 016 ...`.

When the work is merged, move its folder into `archive/`. From then on it is frozen like the others.
