package com.minewaku.chatter.profile.profile.internal.application.command;

import com.minewaku.chatter.profile.profile.api.command.SweepPendingUploadsUseCase;
import com.minewaku.chatter.profile.profile.internal.model.OwnedImage;
import com.minewaku.chatter.profile.profile.internal.model.PendingUpload;
import com.minewaku.chatter.profile.profile.internal.port.ImageStorage;
import com.minewaku.chatter.profile.profile.internal.port.repository.PendingUploadRepository;
import com.minewaku.chatter.profile.profile.internal.port.repository.ProfileRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Deletes the keys the ledger says are no longer needed: abandoned uploads, replaced and removed images, refused
 * files. Each due row is handled in its own transaction under a lock the other workers skip: delete the object (a
 * missing one counts as success), then delete the row. An image its profile holds keeps its file; only the row goes, its
 * ticket being closed. When the delete fails the row is not dropped but postponed, so
 * one stubborn key can neither be lost nor hold up the rows behind it; it is retried until it works.
 */
@Service
public class SweepPendingUploadsService implements SweepPendingUploadsUseCase {

    private static final Logger log = LoggerFactory.getLogger(SweepPendingUploadsService.class);

    private enum Outcome {
        DELETED,
        KEPT,
        FAILED
    }

    private final ImageStorage storage;
    private final ProfileRepository profiles;
    private final PendingUploadRepository pending;
    private final SweepPolicy policy;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public SweepPendingUploadsService(
            ImageStorage storage,
            ProfileRepository profiles,
            PendingUploadRepository pending,
            SweepPolicy policy,
            Clock clock,
            TransactionTemplate transaction) {
        this.storage = storage;
        this.profiles = profiles;
        this.pending = pending;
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
        Optional<PendingUpload> due = pending.lockNextDue(now);
        if (due.isEmpty()) {
            return null;
        }
        PendingUpload upload = due.get();
        try {
            OwnedImage image = upload.image();
            boolean current =
                    profiles.getOrDefault(image.userId()).slotHolding(image.imageId()).isPresent();
            if (!current) {
                storage.delete(image);
            }
            pending.delete(image.imageId());
            return current ? Outcome.KEPT : Outcome.DELETED;
        } catch (RuntimeException e) {
            pending.postpone(upload.image().imageId(), now.plus(policy.retryDelay()));
            log.error(
                    "image sweep failed, will retry userId={} slot={} imageId={}",
                    upload.image().userId().value(),
                    upload.image().slot(),
                    upload.image().imageId().value(),
                    e);
            return Outcome.FAILED;
        }
    }
}
