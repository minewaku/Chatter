package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.CompleteAttachmentUploadUseCase;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException.Reason;
import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.UploadState;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage.FileHead;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.shared.image.ImageSniffer;
import com.minewaku.chatter.message.shared.image.SniffedImage;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Completes an upload: checks the file arrived and learns what it really is, so the send path never has to call the
 * storage.
 *
 * <p>The only storage call is the read of the file's size and first bytes, before any write, so a failure there changes
 * nothing and the client can repeat the call. Images are judged by their own bytes: a file declared as an image type
 * this service reads must really be one, and its sniffed type and dimensions replace what was declared. Any other file
 * keeps its declared type. A refused file is turned into a discarded row and the sweeper deletes it once its ticket is closed; this service never
 * deletes from storage. Completing twice gives the first result.
 */
@Service
public class CompleteAttachmentUploadService implements CompleteAttachmentUploadUseCase {

    private final AttachmentStorage storage;
    private final AttachmentUploadRepository uploads;
    private final AttachmentPolicy policy;
    private final Clock clock;

    public CompleteAttachmentUploadService(
            AttachmentStorage storage, AttachmentUploadRepository uploads, AttachmentPolicy policy, Clock clock) {
        this.storage = storage;
        this.uploads = uploads;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public Result handle(Command command) {
        UserId ownerId = UserId.of(command.userId());
        AttachmentId attachmentId = AttachmentId.tryParse(command.attachmentId())
                .orElseThrow(() -> rejected(Reason.UPLOAD_NOT_FOUND)); // never echo the client's text
        Instant now = clock.instant();

        AttachmentUpload upload =
                uploads.find(ownerId, attachmentId).orElseThrow(() -> rejected(Reason.UPLOAD_NOT_FOUND));
        if (upload.isCompleted()) {
            return result(upload.attachment(), true);
        }
        if (upload.state() != UploadState.PENDING) {
            throw rejected(Reason.UPLOAD_NOT_FOUND);
        }
        if (upload.isExpiredAt(now)) {
            throw rejected(Reason.UPLOAD_EXPIRED);
        }

        FileHead head = storage.readHead(upload.file(), policy.inspectBytes())
                .orElseThrow(() -> rejected(Reason.UPLOAD_INCOMPLETE));
        policy.checkStoredSize(head.size()).ifPresent(reason -> {
            throw discardAndRefuse(upload, reason);
        });
        Attachment declared = upload.attachment();
        Optional<SniffedImage> sniffed = ImageSniffer.sniff(head.firstBytes());
        if (sniffed.isEmpty() && AttachmentPolicy.isSniffableImage(declared.contentType())) {
            throw discardAndRefuse(upload, Reason.UNREADABLE_IMAGE);
        }
        Attachment verified = new Attachment(
                attachmentId,
                declared.fileName(),
                sniffed.map(SniffedImage::contentType).orElse(declared.contentType()),
                head.size(),
                sniffed.map(SniffedImage::width).orElse(null),
                sniffed.map(SniffedImage::height).orElse(null));

        Instant expiresAt = now.plus(policy.uploadedLifetime());
        if (uploads.markUploaded(ownerId, verified, expiresAt, expiresAt.plus(policy.grace()))) {
            return result(verified, false);
        }
        // another completion of the same upload won the race, or the row moved on meanwhile
        return uploads.find(ownerId, attachmentId)
                .filter(AttachmentUpload::isCompleted)
                .map(finished -> result(finished.attachment(), true))
                .orElseThrow(() -> rejected(Reason.UPLOAD_NOT_FOUND));
    }

    /** The ticket may still be used, so the row stays due at its close; the sweeper deletes the file then. */
    private AttachmentUploadRejectedException discardAndRefuse(AttachmentUpload upload, Reason reason) {
        uploads.discard(upload.id());
        return rejected(reason);
    }

    private static AttachmentUploadRejectedException rejected(Reason reason) {
        return new AttachmentUploadRejectedException(reason);
    }

    private static Result result(Attachment attachment, boolean alreadyCompleted) {
        return new Result(
                attachment.id().value().toString(),
                attachment.fileName(),
                attachment.contentType(),
                attachment.size(),
                attachment.width(),
                attachment.height(),
                alreadyCompleted);
    }
}
