package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.SweepAttachmentUploadsUseCase;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Handles the ledger rows that are due, each in its own transaction under a lock the other workers skip.
 *
 * <ul>
 *   <li>Pending, uploaded or discarded: nothing will use the file any more. Delete it, then the row.
 *   <li>Claimed or releasing: the row was written before a change to a message that may or may not have happened. The
 *       message decides: when it exists and holds the file, the file belongs to it and only the row goes; otherwise
 *       the file is deleted. A file is never deleted without this look at the message.
 * </ul>
 *
 * <p>When a storage or message-store call fails the row is postponed, not dropped, so one stubborn row can neither be
 * lost nor hold up the rows behind it.
 */
@Service
public class SweepAttachmentUploadsService implements SweepAttachmentUploadsUseCase {

    private static final Logger log = LoggerFactory.getLogger(SweepAttachmentUploadsService.class);

    private enum Outcome {
        DELETED,
        KEPT,
        FAILED
    }

    private final AttachmentStorage storage;
    private final AttachmentUploadRepository uploads;
    private final MessageRepository messages;
    private final SweepPolicy policy;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public SweepAttachmentUploadsService(
            AttachmentStorage storage,
            AttachmentUploadRepository uploads,
            MessageRepository messages,
            SweepPolicy policy,
            Clock clock,
            TransactionTemplate transaction) {
        this.storage = storage;
        this.uploads = uploads;
        this.messages = messages;
        this.policy = policy;
        this.clock = clock;
        this.transaction = transaction;
    }

    @Override
    public Result handle(Command command) {
        int deleted = 0;
        int kept = 0;
        int failed = 0;
        Instant now = clock.instant();
        for (int handled = 0; handled < policy.batchSize(); handled++) {
            Outcome outcome = transaction.execute(status -> sweepOne(now));
            if (outcome == null) {
                break;
            }
            switch (outcome) {
                case DELETED -> deleted++;
                case KEPT -> kept++;
                case FAILED -> failed++;
            }
        }
        return new Result(deleted, kept, failed);
    }

    /** Null when no row is due. */
    private Outcome sweepOne(Instant now) {
        AttachmentUpload row = uploads.lockNextDue(now).orElse(null);
        if (row == null) {
            return null;
        }
        try {
            if (isHeldByItsMessage(row)) {
                uploads.delete(row.id());
                return Outcome.KEPT;
            }
            storage.delete(row.file());
            uploads.delete(row.id());
            return Outcome.DELETED;
        } catch (RuntimeException e) {
            uploads.postpone(row.id(), now.plus(policy.retryDelay()));
            log.error(
                    "attachment sweep failed, will retry attachmentId={} channelId={} state={}",
                    row.id().value(),
                    row.channelId().value(),
                    row.state(),
                    e);
            return Outcome.FAILED;
        }
    }

    private boolean isHeldByItsMessage(AttachmentUpload row) {
        return switch (row.state()) {
            case CLAIMED, RELEASING -> messages.find(row.channelId(), row.messageId())
                    .map(message -> message.holds(row.id()))
                    .orElse(false);
            case PENDING, UPLOADED, DISCARDED -> false;
        };
    }
}
