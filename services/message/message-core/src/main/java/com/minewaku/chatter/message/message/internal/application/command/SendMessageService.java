package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.SendMessageUseCase;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException.Reason;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageContent;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.SendNonce;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.MessageEventPublisher;
import com.minewaku.chatter.message.message.internal.port.MessageIdGenerator;
import com.minewaku.chatter.message.message.internal.port.SendDeduplication;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends a message, already holding its attachments, with one write to the message store and no storage call.
 *
 * <p>The order is what keeps files safe when a step fails. 1. Everything the client sent is validated. 2. The nonce is
 * reserved, so a retry reuses the first attempt's message id. 3. The uploads are claimed for that id, all or none, and
 * the message is built inside the same transaction, so a message the model refuses leaves no claim behind. 4. The
 * message is written. 5. The claimed rows are removed: the files now belong to the message. A row whose ticket is still open stays
 * until the sweeper finds the message holding the file, so a ticket never outlives its row. 6. The message is
 * announced.
 *
 * <p>A failure after step 3 leaves the rows claimed. A retry with the same nonce claims them again and finishes;
 * without one, the sweeper looks at the message after the grace and keeps the files only if the message holds them.
 * Steps 5 and 6 are best effort for the same reason: a missed row removal is done by the sweeper, a missed
 * announcement is caught up by clients reading history.
 */
@Service
public class SendMessageService implements SendMessageUseCase {

    private static final Logger log = LoggerFactory.getLogger(SendMessageService.class);

    private final MessageRepository messages;
    private final AttachmentUploadRepository uploads;
    private final ChannelMembership membership;
    private final SendDeduplication deduplication;
    private final MessageIdGenerator messageIds;
    private final MessageEventPublisher events;
    private final AttachmentPolicy policy;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public SendMessageService(
            MessageRepository messages,
            AttachmentUploadRepository uploads,
            ChannelMembership membership,
            SendDeduplication deduplication,
            MessageIdGenerator messageIds,
            MessageEventPublisher events,
            AttachmentPolicy policy,
            Clock clock,
            TransactionTemplate transaction) {
        this.messages = messages;
        this.uploads = uploads;
        this.membership = membership;
        this.deduplication = deduplication;
        this.messageIds = messageIds;
        this.events = events;
        this.policy = policy;
        this.clock = clock;
        this.transaction = transaction;
    }

    @Override
    public Result handle(Command command) {
        // 1. validate everything before any write
        UserId authorId = UserId.of(command.userId());
        ChannelId channelId = ChannelId.of(command.channelId());
        MessageContent content = MessageContent.of(command.content());
        MessageId replyTo = command.replyTo() == null ? null : MessageId.of(command.replyTo());
        Set<AttachmentId> attachmentIds = parseAttachmentIds(command.attachmentIds());
        SendNonce nonce = command.nonce() == null ? null : SendNonce.of(command.nonce());
        if (nonce == null && !attachmentIds.isEmpty()) {
            throw new InvalidValueException(
                    SendNonce.FIELD, "nonce_required", "A message with attachments needs a nonce.");
        }
        if (content.isEmpty() && attachmentIds.isEmpty()) {
            throw new InvalidValueException(
                    MessageContent.FIELD, "message_empty", "A message needs text or at least one attachment.");
        }
        ChannelAccess access = membership.accessOf(authorId, channelId);
        if (!access.canPost()) {
            throw new MessageAccessDeniedException(MessageAccessDeniedException.Reason.NOT_A_MEMBER);
        }

        // 2. a retry reuses the first attempt's id; when that attempt was written, it is the answer
        MessageId messageId = messageIds.next();
        if (nonce != null) {
            Optional<MessageId> earlier = deduplication.reserve(channelId, authorId, nonce, messageId);
            if (earlier.isPresent()) {
                messageId = earlier.get();
                if (messages.find(channelId, messageId).isPresent()) {
                    return new Result(messageId.value(), true);
                }
            }
        }

        // 3. claim the uploads and build the message, all or nothing
        MessageId id = messageId;
        Message message = transaction.execute(status -> {
            List<Attachment> attachments = claim(authorId, channelId, attachmentIds, id);
            return new Message(id, channelId, authorId, content, replyTo, attachments, null);
        });

        // 4. the commit point
        messages.save(message);

        // 5. and 6. best effort, see the class comment
        if (!attachmentIds.isEmpty()) {
            try {
                uploads.deleteClaimed(id, attachmentIds, clock.instant());
            } catch (RuntimeException e) {
                log.warn("claimed upload rows left for the sweeper messageId={}", id.value(), e);
            }
        }
        try {
            events.created(access.guildId(), message, nonce);
        } catch (RuntimeException e) {
            log.warn("message created but not announced messageId={}", id.value(), e);
        }
        return new Result(id.value(), false);
    }

    /** The attachments in the order the client named them. Refuses unless every one of them was claimed. */
    private List<Attachment> claim(
            UserId authorId, ChannelId channelId, Set<AttachmentId> attachmentIds, MessageId id) {
        if (attachmentIds.isEmpty()) {
            return List.of();
        }
        Instant now = clock.instant();
        List<AttachmentUpload> claimed =
                uploads.claim(authorId, channelId, attachmentIds, id, now, now.plus(policy.grace()));
        if (claimed.size() != attachmentIds.size()) {
            throw new AttachmentUploadRejectedException(Reason.ATTACHMENT_NOT_USABLE); // rolls the claims back
        }
        Map<AttachmentId, Attachment> byId = claimed.stream()
                .map(AttachmentUpload::attachment)
                .collect(Collectors.toMap(Attachment::id, Function.identity()));
        return attachmentIds.stream().map(byId::get).toList();
    }

    private static Set<AttachmentId> parseAttachmentIds(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return Set.of();
        }
        if (raw.size() > Message.MAX_ATTACHMENTS) {
            throw new AttachmentUploadRejectedException(Reason.TOO_MANY_FILES);
        }
        Set<AttachmentId> ids = new LinkedHashSet<>();
        for (String text : raw) {
            AttachmentId attachmentId = AttachmentId.tryParse(text)
                    .orElseThrow(() -> new AttachmentUploadRejectedException(Reason.ATTACHMENT_NOT_USABLE));
            if (!ids.add(attachmentId)) {
                throw new InvalidValueException(
                        "attachments", "duplicate_attachment", "An attachment can be sent once per message.");
            }
        }
        return ids;
    }
}
