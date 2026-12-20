# 019: Password reset by email

**Service(s)**: identity-access, frontend
**Status**: In progress

## Goal

Someone who forgot their password can set a new one through a link mailed to their address. Until now the password
could only be changed by a signed-in user who knew the current one, so forgetting it lost the account.

## Decisions

- **Same proof mechanism as the other mailed links**: a new `VerificationPurpose.PASSWORD_RESET` with its own Redis key
  family, so a token of one purpose never works for another.
- **Mailed tokens are now 256 random bits, for every purpose.** They were UUIDv7, whose generator only adds 1 within the
  same millisecond: someone asking for a reset together with their victim could have derived the victim's token.
- **The link lives 1 hour** (the others 24): it gives access to the account. It works once; a newer link replaces it.
- **The request always answers 202**, also without an account or when the mail fails, and counts every address. The
  answer's time still differs, because mail is sent inside the request; registration already tells whether an address
  is taken (409), so this reveals nothing new.
- **Only an `ACTIVE` account gets a mail.** A pending one verifies its email first; a locked or suspended one must not
  get back in this way.
- **A reset signs out every session and drops a pending email change**: whoever knew the old password keeps nothing.
  It also clears the sign-in throttle, so the owner can sign in at once.
- **Changing the password or the email makes an earlier reset link useless.**
- **The new password may equal the old one**: the owner does not remember it, and refusing would confirm it.
- **The confirm call is a `POST` with the token in the body**; opening the link alone changes nothing, so mail scanners
  that follow links do not use it up.

## Out of scope

- A "your password was changed" notice mail
- Signing in automatically after the reset

## Acceptance

- [x] Request, open the link, set a password: the new one signs in, the old one does not, old sessions are over.
- [x] Unknown, pending and locked addresses answer 202 and get no mail.
- [x] A used, expired, replaced or foreign token answers 400 `invalid_or_expired_token`; a weak password answers 400
      `validation_failed` and leaves the token usable.
- [x] A second request within a minute answers 429.

## Tasks

- [x] T1 identity-access: core, adapters, endpoints, tests. Verify: `./mvnw test`
- [x] T2 frontend: "Forgot password?", `/forgot-password`, `/reset-password`; e2e tests

## Docs to update

- [x] `services/identity-access/README.md`, `frontend/docs/api.md`, generated API types
