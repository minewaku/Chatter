package com.minewaku.chatter.profile.profile.internal.port.repository;

import com.minewaku.chatter.profile.profile.internal.model.ImageId;
import com.minewaku.chatter.profile.profile.internal.model.ImageSlot;
import com.minewaku.chatter.profile.profile.internal.model.OwnedImage;
import com.minewaku.chatter.profile.profile.internal.model.PendingUpload;
import com.minewaku.chatter.profile.profile.internal.model.UserId;
import java.time.Instant;
import java.util.Optional;

/**
 * The upload ledger: every key the service authorized or retired, until it is deleted or is a profile's image with a
 * closed ticket. Rows are written in the same transaction as the change that creates them, and always before the storage
 * call they announce. No write ever makes a row due before its {@code ticketClosedAt}.
 */
public interface PendingUploadRepository {

    /** The pending ticket of this user with this image id, if any. */
    Optional<PendingUpload> findPending(UserId userId, ImageId imageId);

    /**
     * Like {@link #findPending(UserId, ImageId)} but holds an exclusive lock on the row until the surrounding transaction
     * ends. Must be called inside a transaction.
     */
    Optional<PendingUpload> lockPending(UserId userId, ImageId imageId);

    /** Adds a pending ticket. A user may hold any number of them, also for one slot. */
    void insert(PendingUpload upload);

    /**
     * The file became the profile's image: the row stops being pending and stays until its ticket is closed, when the
     * sweeper finds the profile holding it and removes only the row.
     */
    void markCurrent(ImageId imageId);

    /** A refused file: no longer pending; deleted once its ticket is closed. */
    void discard(ImageId imageId);

    /**
     * A profile's former image: due at {@code now}, or when its ticket closes if that is later. Writes a row when there
     * is none (the ticket was closed then).
     */
    void retire(OwnedImage image, Instant now);

    /** Turns every pending ticket of the user into a discard row, keeping its {@code deleteAfter}. */
    void discardAllPending(UserId userId);

    /**
     * Turns every pending ticket of the user for this slot into a discard row, keeping its {@code deleteAfter}: an
     * upload of such a ticket may still arrive, so its key is swept only after the grace.
     */
    void discardPending(UserId userId, ImageSlot slot);

    /** Removes the row of an image: its key is gone, or its ticket is closed and a profile holds it. No-op when there is none. */
    void delete(ImageId imageId);

    /**
     * Takes the oldest row whose {@code deleteAfter} has passed and that no other worker holds, locking it until the
     * surrounding transaction ends. Must be called inside a transaction.
     */
    Optional<PendingUpload> lockNextDue(Instant now);

    /** Moves a row's {@code deleteAfter} forward after a failed sweep, so it does not block the rows behind it. */
    void postpone(ImageId imageId, Instant deleteAfter);
}
