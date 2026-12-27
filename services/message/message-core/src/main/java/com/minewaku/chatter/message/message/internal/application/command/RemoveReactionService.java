package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.RemoveReactionUseCase;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException.Reason;
import com.minewaku.chatter.message.message.api.exception.MessageNotFoundException;
import com.minewaku.chatter.message.message.internal.model.Emoji;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.MessageEventPublisher;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.message.internal.port.repository.ReactionRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Removes a reaction and announces it, only when it was there. Anyone's for the guild's owner, else one's own. */
@Service
public class RemoveReactionService implements RemoveReactionUseCase {

    private static final Logger log = LoggerFactory.getLogger(RemoveReactionService.class);

    private final MessageRepository messages;
    private final ReactionRepository reactions;
    private final ChannelMembership membership;
    private final MessageEventPublisher events;

    public RemoveReactionService(
            MessageRepository messages,
            ReactionRepository reactions,
            ChannelMembership membership,
            MessageEventPublisher events) {
        this.messages = messages;
        this.reactions = reactions;
        this.membership = membership;
        this.events = events;
    }

    @Override
    public Result handle(Command command) {
        UserId requesterId = UserId.of(command.userId());
        UserId reactorId = UserId.of(command.reactorId());
        ChannelId channelId = ChannelId.of(command.channelId());
        MessageId messageId = MessageId.of(command.messageId());
        ChannelAccess access = membership.accessOf(requesterId, channelId);
        if (!access.canPost()) { // checked first, so a stranger learns nothing about ids
            throw new MessageAccessDeniedException(Reason.NOT_A_MEMBER);
        }
        if (!reactorId.equals(requesterId) && !access.isOwner()) {
            throw new MessageAccessDeniedException(Reason.NOT_THE_OWNER);
        }
        Emoji emoji = Emoji.of(command.emoji());
        if (messages.find(channelId, messageId).isEmpty()) {
            throw new MessageNotFoundException();
        }

        boolean removed = reactions.remove(channelId, messageId, emoji, reactorId);
        if (removed) {
            try {
                events.reactionRemoved(access.guildId(), channelId, messageId, emoji, reactorId);
            } catch (RuntimeException e) {
                log.warn("reaction removed but not announced messageId={}", messageId.value(), e);
            }
        }
        return new Result(removed);
    }
}
