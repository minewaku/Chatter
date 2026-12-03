package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.RequestAttachmentUploadsUseCase;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException.Reason;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage.UploadTicket;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import com.minewaku.chatter.message.shared.port.UniqueStringIdGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Issues one upload ticket per file. Every file is checked before anything is written, so a request is accepted or
 * refused whole. The ledger rows are written <em>before</em> any ticket is signed: a crash can then only leave a row
 * for a key that never received a file, which the sweeper deletes as a no-op; the reverse order could leave a file
 * nothing knows about.
 */
@Service
public class RequestAttachmentUploadsService implements RequestAttachmentUploadsUseCase {

    private final AttachmentStorage storage;
    private final AttachmentUploadRepository uploads;
    private final ChannelMembership membership;
    private final AttachmentPolicy policy;
    private final UniqueStringIdGenerator ids;
    private final Clock clock;

    public RequestAttachmentUploadsService(
            AttachmentStorage storage,
            AttachmentUploadRepository uploads,
            ChannelMembership membership,
            AttachmentPolicy policy,
            UniqueStringIdGenerator ids,
            Clock clock) {
        this.storage = storage;
        this.uploads = uploads;
        this.membership = membership;
        this.policy = policy;
        this.ids = ids;
        this.clock = clock;
    }

    @Override
    public Result handle(Command command) {
        UserId ownerId = UserId.of(command.userId());
        ChannelId channelId = ChannelId.of(command.channelId());
        List<FileToUpload> files = command.files();
        if (files == null || files.isEmpty()) {
            throw new InvalidValueException("files", "files_empty", "At least one file is needed.");
        }
        if (files.size() > Message.MAX_ATTACHMENTS) {
            throw new AttachmentUploadRejectedException(Reason.TOO_MANY_FILES);
        }
        if (!membership.canPost(ownerId, channelId)) {
            throw new MessageAccessDeniedException(MessageAccessDeniedException.Reason.NOT_A_MEMBER);
        }

        Instant now = clock.instant();
        List<AttachmentUpload> issued = new ArrayList<>(files.size());
        for (FileToUpload file : files) {
            Attachment declared = new Attachment(
                    AttachmentId.of(ids.nextId()), file.fileName(), file.contentType(), file.sizeBytes(), null, null);
            policy.checkRequest(declared).ifPresent(reason -> {
                throw new AttachmentUploadRejectedException(reason);
            });
            issued.add(AttachmentUpload.issue(
                    channelId, ownerId, declared, now, policy.ticketLifetime(), policy.grace()));
        }
        uploads.insertAll(issued);

        List<Ticket> tickets = new ArrayList<>(issued.size());
        for (AttachmentUpload upload : issued) {
            UploadTicket ticket = storage.issueUpload(
                    upload.file(), upload.attachment(), Duration.between(now, upload.expiresAt()));
            tickets.add(new Ticket(
                    upload.id().value().toString(),
                    ticket.url(),
                    ticket.method(),
                    ticket.headers(),
                    ticket.fields(),
                    upload.expiresAt())); // the ledger's expiry is the one completion enforces
        }
        return new Result(List.copyOf(tickets));
    }
}
