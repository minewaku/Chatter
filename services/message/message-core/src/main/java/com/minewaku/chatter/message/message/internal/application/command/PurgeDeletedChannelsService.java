package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.PurgeDeletedChannelsUseCase;
import com.minewaku.chatter.message.message.internal.model.ChannelPurge;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.message.internal.port.repository.ChannelPurgeRepository;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.message.internal.port.repository.ReactionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Purges deleted channels, one per transaction under a lock the other workers skip. The order keeps every file known
 * until it is gone: first the stored files, by the channel's prefix, then the ledger rows that described them, then the
 * reactions, then the messages, and the purge row last. Every step is safe to repeat, so a failure postpones the row
 * and the next try starts over.
 *
 * <p>No message can reference a file any more: the channel is gone, so nothing can be read or posted there, and the
 * grace before a purge is due lets sends already under way finish first. A channel waits further while one of its
 * upload tickets can still deliver a file, since a signed address cannot be revoked.
 */
@Service
public class PurgeDeletedChannelsService implements PurgeDeletedChannelsUseCase {

    private static final Logger log = LoggerFactory.getLogger(PurgeDeletedChannelsService.class);

    private enum Outcome {
        PURGED,
        WAITING,
        FAILED
    }

    private final ChannelPurgeRepository purges;
    private final AttachmentStorage storage;
    private final AttachmentUploadRepository uploads;
    private final MessageRepository messages;
    private final ReactionRepository reactions;
    private final SweepPolicy policy;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public PurgeDeletedChannelsService(
            ChannelPurgeRepository purges,
            AttachmentStorage storage,
            AttachmentUploadRepository uploads,
            MessageRepository messages,
            ReactionRepository reactions,
            SweepPolicy policy,
            Clock clock,
            TransactionTemplate transaction) {
        this.purges = purges;
        this.storage = storage;
        this.uploads = uploads;
        this.messages = messages;
        this.reactions = reactions;
        this.policy = policy;
        this.clock = clock;
        this.transaction = transaction;
    }

    @Override
    public Result handle(Command command) {
        int purged = 0;
        int failed = 0;
        Instant now = clock.instant();
        for (int handled = 0; handled < policy.batchSize(); handled++) {
            Outcome outcome = transaction.execute(status -> purgeOne(now));
            if (outcome == null) {
                break;
            }
            switch (outcome) {
                case PURGED -> purged++;
                case FAILED -> failed++;
                case WAITING -> {}
            }
        }
        return new Result(purged, failed);
    }

    /** Null when no channel is due. */
    private Outcome purgeOne(Instant now) {
        ChannelPurge purge = purges.lockNextDue(now).orElse(null);
        if (purge == null) {
            return null;
        }
        try {
            // a ticket issued just before the channel was deleted could upload again into a purged prefix
            Optional<Instant> ticketClose =
                    uploads.latestTicketClose(purge.channelId()).filter(close -> close.isAfter(now));
            if (ticketClose.isPresent()) {
                purges.postpone(purge.channelId(), ticketClose.get());
                return Outcome.WAITING;
            }
            int files = storage.deleteAllIn(purge.channelId());
            uploads.deleteAllIn(purge.channelId());
            reactions.deleteAllIn(purge.channelId(), purge.channelCreatedAt(), now);
            messages.deleteAllIn(purge.channelId(), purge.channelCreatedAt(), now);
            purges.delete(purge.channelId());
            log.info("channel purged channelId={} files={}", purge.channelId().value(), files);
            return Outcome.PURGED;
        } catch (RuntimeException e) {
            purges.postpone(purge.channelId(), now.plus(policy.retryDelay()));
            log.error("channel purge failed, will retry channelId={}", purge.channelId().value(), e);
            return Outcome.FAILED;
        }
    }
}
