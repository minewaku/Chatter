package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.EditMessageUseCase;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException.Reason;
import com.minewaku.chatter.message.message.api.exception.MessageNotFoundException;
import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageContent;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.MessageEventPublisher;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Edits a message. Dropped attachments are released the same way a deleted message releases its files: recorded as
 * releasing <em>before</em> the edited message is written, so if the write fails the message still holds them and the
 * sweeper keeps them. A kept id that the message does not hold is refused rather than ignored, so a client working
 * from a stale copy learns about it.
 */
@Service
public class EditMessageService implements EditMessageUseCase {

    private static final Logger log = LoggerFactory.getLogger(EditMessageService.class);

    private final MessageRepository messages;
    private final AttachmentUploadRepository uploads;
    private final ChannelMembership membership;
    private final MessageEventPublisher events;
    private final AttachmentPolicy policy;
    private final Clock clock;

    public EditMessageService(
            MessageRepository messages,
            AttachmentUploadRepository uploads,
            ChannelMembership membership,
            MessageEventPublisher events,
            AttachmentPolicy policy,
            Clock clock) {
        this.messages = messages;
        this.uploads = uploads;
        this.membership = membership;
        this.events = events;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public Result handle(Command command) {
        UserId requesterId = UserId.of(command.userId());
        ChannelId channelId = ChannelId.of(command.channelId());
        MessageId messageId = MessageId.of(command.messageId());
        MessageContent newContent = command.content() == null ? null : MessageContent.of(command.content());
        ChannelAccess access = membership.accessOf(requesterId, channelId);
        if (!access.canPost()) {
            throw new MessageAccessDeniedException(Reason.NOT_A_MEMBER);
        }
        Message message = messages.find(channelId, messageId).orElseThrow(MessageNotFoundException::new);
        if (!message.isAuthoredBy(requesterId)) {
            throw new MessageAccessDeniedException(Reason.NOT_THE_AUTHOR);
        }

        List<Attachment> kept = keptAttachments(message, command.keptAttachmentIds());
        MessageContent content = newContent == null ? message.content() : newContent;
        if (content.equals(message.content()) && kept.size() == message.attachments().size()) {
            return new Result(false);
        }
        Instant now = clock.instant();
        Message edited = new Message(
                message.id(), channelId, message.authorId(), content, message.replyTo(), kept, now); // validates

        List<AttachmentUpload> dropped = message.attachments().stream()
                .filter(attachment -> !kept.contains(attachment))
                .map(attachment -> AttachmentUpload.releasing(
                        channelId, message.authorId(), attachment, messageId, now, policy.grace()))
                .toList();
        if (!dropped.isEmpty()) {
            uploads.release(dropped);
        }
        messages.save(edited);

        try {
            events.edited(access.guildId(), edited);
        } catch (RuntimeException e) {
            log.warn("message edited but not announced messageId={}", messageId.value(), e);
        }
        return new Result(true);
    }

    private static List<Attachment> keptAttachments(Message message, List<String> keptIds) {
        if (keptIds == null) {
            return message.attachments();
        }
        Set<AttachmentId> wanted = new HashSet<>();
        for (String text : keptIds) {
            Optional<AttachmentId> id = AttachmentId.tryParse(text);
            if (id.isEmpty() || !message.holds(id.get()) || !wanted.add(id.get())) {
                throw new InvalidValueException(
                        "keptAttachmentIds",
                        "attachment_not_in_message",
                        "Only attachments the message holds can be kept, each once.");
            }
        }
        return message.attachments().stream()
                .filter(attachment -> wanted.contains(attachment.id()))
                .toList();
    }
}
