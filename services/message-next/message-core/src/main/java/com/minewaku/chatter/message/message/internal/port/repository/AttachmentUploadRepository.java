package com.minewaku.chatter.message.message.internal.port.repository;

import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The upload ledger: every stored file that no message is known to reference, and every ticket that can still deliver
 * a file. Rows are always written before the storage or message-store change they announce. Every state change is one
 * conditional statement, so two workers racing for a row cannot both win.
 *
 * <p>No row is ever due, and none is ever removed, before its {@code ticketClosedAt}: a signed upload address cannot
 * be revoked, and a file deleted while it still works could be uploaded again with nothing left to know about it. So a
 * missing row always means its ticket is closed.
 */
public interface AttachmentUploadRepository {

    /** Adds new tickets, all or none. */
    void insertAll(List<AttachmentUpload> uploads);

    /** The row of this owner with this id, in any state. */
    Optional<AttachmentUpload> find(UserId ownerId, AttachmentId attachmentId);

    /**
     * {@code PENDING} to {@code UPLOADED}, storing what the file really is. Returns false when the row is not a pending
     * row of this owner any more (another completion won, or it was swept).
     */
    boolean markUploaded(UserId ownerId, Attachment verified, Instant expiresAt, Instant deleteAfter);

    /**
     * {@code PENDING} to {@code DISCARDED}. It stays due when it was, at the close of its ticket: the client may still
     * upload through it. No-op for any other state.
     */
    void discard(AttachmentId attachmentId);

    /**
     * Claims the uploads for a message: turns each row that is {@code UPLOADED}, not expired at {@code now}, owned by
     * {@code ownerId} and asked for {@code channelId} into {@code CLAIMED} for {@code messageId}, due at
     * {@code deleteAfter} or at the close of its ticket, whichever is later. A row already {@code CLAIMED} for the
     * same message is claimed again, so a retried send can finish. Returns the rows it claimed; the caller compares
     * their number with what it asked for, inside a transaction, and rolls back when they differ.
     */
    List<AttachmentUpload> claim(
            UserId ownerId,
            ChannelId channelId,
            Set<AttachmentId> attachmentIds,
            MessageId messageId,
            Instant now,
            Instant deleteAfter);

    /**
     * Removes the {@code CLAIMED} rows of this message whose ticket is closed at {@code now}: the message is written
     * and now holds the files. A row whose ticket is still open stays until the sweeper finds the message holding it.
     */
    void deleteClaimed(MessageId messageId, Set<AttachmentId> attachmentIds, Instant now);

    /**
     * Records files a message is about to stop holding as {@code RELEASING}: inserts each row, or turns an existing
     * row of the same id into the given one. An existing row keeps the close of its ticket, and is due no earlier.
     */
    void release(List<AttachmentUpload> rows);

    /** The latest close of a ticket among the rows of a channel; empty when the channel has no row with one. */
    Optional<Instant> latestTicketClose(ChannelId channelId);

    /**
     * Takes the oldest row whose {@code deleteAfter} has passed and that no other worker holds, locking it until the
     * surrounding transaction ends. Must be called inside a transaction.
     */
    Optional<AttachmentUpload> lockNextDue(Instant now);

    /** Moves a row's {@code deleteAfter} forward after a failure, so it does not block the rows behind it. */
    void postpone(AttachmentId attachmentId, Instant deleteAfter);

    /** Removes a row. No-op when there is none. */
    void delete(AttachmentId attachmentId);

    /** Removes every row of a channel, whatever its state: used once the channel's files are all deleted. */
    void deleteAllIn(ChannelId channelId);
}
