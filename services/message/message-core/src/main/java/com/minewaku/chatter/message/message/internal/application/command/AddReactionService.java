package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.AddReactionUseCase;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException.Reason;
import com.minewaku.chatter.message.message.api.exception.MessageNotFoundException;
import com.minewaku.chatter.message.message.internal.model.Emoji;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.Reaction;
import com.minewaku.chatter.message.message.internal.model.ReactionSummary;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.MessageEventPublisher;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.message.internal.port.repository.ReactionRepository;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Adds a reaction and announces it, only when it is new. The limit of different emoji is read before the write, so
 * two first reactions racing each other may leave one more than the limit; that is accepted.
 */
@Service
public class AddReactionService implements AddReactionUseCase {

    private static final Logger log = LoggerFactory.getLogger(AddReactionService.class);

    private final MessageRepository messages;
    private final ReactionRepository reactions;
    private final ChannelMembership membership;
    private final MessageEventPublisher events;
    private final Clock clock;

    public AddReactionService(
            MessageRepository messages,
            ReactionRepository reactions,
            ChannelMembership membership,
            MessageEventPublisher events,
            Clock clock) {
        this.messages = messages;
        this.reactions = reactions;
        this.membership = membership;
        this.events = events;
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
        Emoji emoji = Emoji.of(command.emoji());
        if (messages.find(channelId, messageId).isEmpty()) {
            throw new MessageNotFoundException();
        }
        List<Emoji> present = reactions.emojiOf(channelId, messageId);
        if (!present.contains(emoji) && present.size() >= ReactionSummary.MAX_EMOJI_PER_MESSAGE) {
            throw new InvalidValueException(
                    Emoji.FIELD, "reaction_limit", "A message must carry at most 20 different reactions.");
        }

        Reaction reaction = new Reaction(channelId, messageId, emoji, requesterId, clock.instant());
        boolean added = reactions.add(reaction);
        if (added) {
            try {
                events.reactionAdded(access.guildId(), reaction);
            } catch (RuntimeException e) {
                log.warn("reaction added but not announced messageId={}", messageId.value(), e);
            }
        }
        return new Result(added);
    }
}
