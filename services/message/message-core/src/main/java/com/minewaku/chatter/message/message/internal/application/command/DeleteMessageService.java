package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.DeleteMessageUseCase;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException.Reason;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.MessageEventPublisher;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.message.internal.port.repository.ReactionRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Deletes a message and releases its files. The files are recorded as releasing <em>before</em> the message is
 * deleted: if the delete then fails, the message still holds them and the sweeper, which looks at the message first,
 * keeps them; the reverse order could leave files nothing knows about. The author or the guild's owner may delete
 * (research R14); the delete is the same whoever does it.
 */
@Service
public class DeleteMessageService implements DeleteMessageUseCase {

    private static final Logger log = LoggerFactory.getLogger(DeleteMessageService.class);

    private final MessageRepository messages;
    private final ReactionRepository reactions;
    private final AttachmentUploadRepository uploads;
    private final ChannelMembership membership;
    private final MessageEventPublisher events;
    private final AttachmentPolicy policy;
    private final Clock clock;

    public DeleteMessageService(
            MessageRepository messages,
            ReactionRepository reactions,
            AttachmentUploadRepository uploads,
            ChannelMembership membership,
            MessageEventPublisher events,
            AttachmentPolicy policy,
            Clock clock) {
        this.messages = messages;
        this.reactions = reactions;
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
        ChannelAccess access = membership.accessOf(requesterId, channelId);
        if (!access.canPost()) { // checked first, so a stranger learns nothing about ids
            throw new MessageAccessDeniedException(Reason.NOT_A_MEMBER);
        }
        Optional<Message> found = messages.find(channelId, messageId);
        if (found.isEmpty()) {
            return new Result(false);
        }
        Message message = found.get();
        if (!message.isAuthoredBy(requesterId) && !access.isOwner()) {
            throw new MessageAccessDeniedException(Reason.NOT_THE_AUTHOR);
        }

        if (!message.attachments().isEmpty()) {
            Instant now = clock.instant();
            List<AttachmentUpload> releasing = message.attachments().stream()
                    .map(attachment -> AttachmentUpload.releasing(
                            channelId, message.authorId(), attachment, messageId, now, policy.grace()))
                    .toList();
            uploads.release(releasing);
        }
        reactions.deleteFor(channelId, messageId); // before the message: a failure leaves it there to delete again
        messages.delete(channelId, messageId);

        try {
            events.deleted(access.guildId(), channelId, messageId);
        } catch (RuntimeException e) {
            log.warn("message deleted but not announced messageId={}", messageId.value(), e);
        }
        return new Result(true);
    }
}
