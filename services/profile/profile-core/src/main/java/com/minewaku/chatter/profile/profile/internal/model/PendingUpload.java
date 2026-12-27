package com.minewaku.chatter.profile.profile.internal.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * One row of the upload ledger: a storage key the service authorized or retired. Every key that can exist in storage has
 * a row until it is deleted, or until it is a profile's image and its ticket is closed.
 *
 * <ul>
 *   <li>pending ({@code expiresAt} set): a ticket was issued and the upload may still arrive. {@code expiresAt} is the
 *       last moment the ticket works.
 *   <li>otherwise ({@code expiresAt} null) the sweeper looks at it once {@code deleteAfter} has passed: a profile's
 *       current image keeps its file and loses only the row, anything else is deleted.
 * </ul>
 *
 * {@code ticketClosedAt} is the ticket's expiry plus grace, never changed; no row is due before it, because a signed
 * upload cannot be revoked. It is null only for a row written for a key whose ticket is long closed.
 */
public record PendingUpload(OwnedImage image, Instant expiresAt, Instant ticketClosedAt, Instant deleteAfter) {

    public PendingUpload {
        Objects.requireNonNull(image, "image");
        Objects.requireNonNull(deleteAfter, "deleteAfter");
        if (ticketClosedAt != null && deleteAfter.isBefore(ticketClosedAt)) {
            throw new IllegalArgumentException("a row must never be due before its ticket is closed");
        }
    }

    /** A new ticket: usable for {@code ticketLifetime}, its key swept {@code grace} after that. */
    public static PendingUpload issue(OwnedImage image, Instant now, Duration ticketLifetime, Duration grace) {
        Instant expiresAt = now.plus(ticketLifetime);
        Instant closed = expiresAt.plus(grace);
        return new PendingUpload(image, expiresAt, closed, closed);
    }

    public boolean isPending() {
        return expiresAt != null;
    }

    /** True once the ticket can no longer be committed. Only a pending upload expires. */
    public boolean isExpiredAt(Instant now) {
        return isPending() && !now.isBefore(expiresAt);
    }

    /** True when the sweeper may handle the row. */
    public boolean isDueAt(Instant now) {
        return !now.isBefore(deleteAfter);
    }
}
