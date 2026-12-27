package com.minewaku.chatter.message.message.internal.application.query;

import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException.Reason;
import com.minewaku.chatter.message.message.api.exception.MessageNotFoundException;
import com.minewaku.chatter.message.message.api.query.ListReactionUsersUseCase;
import com.minewaku.chatter.message.message.internal.model.Emoji;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.message.internal.port.repository.ReactionRepository;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import org.springframework.stereotype.Service;

@Service
public class ListReactionUsersService implements ListReactionUsersUseCase {

    private final MessageRepository messages;
    private final ReactionRepository reactions;
    private final ChannelMembership membership;

    public ListReactionUsersService(
            MessageRepository messages, ReactionRepository reactions, ChannelMembership membership) {
        this.messages = messages;
        this.reactions = reactions;
        this.membership = membership;
    }

    @Override
    public Result handle(Query query) {
        ChannelId channelId = ChannelId.of(query.channelId());
        MessageId messageId = MessageId.of(query.messageId());
        if (!membership.canPost(UserId.of(query.userId()), channelId)) {
            throw new MessageAccessDeniedException(Reason.NOT_A_MEMBER);
        }
        Emoji emoji = Emoji.of(query.emoji());
        int limit = limitOf(query.limit());
        UserId after = query.after() == null ? null : UserId.of(query.after());
        if (messages.find(channelId, messageId).isEmpty()) {
            throw new MessageNotFoundException();
        }
        return new Result(reactions.users(channelId, messageId, emoji, after, limit).stream()
                .map(UserId::value)
                .toList());
    }

    private static int limitOf(Integer requested) {
        if (requested == null) {
            return DEFAULT_LIMIT;
        }
        if (requested < 1 || requested > MAX_LIMIT) {
            throw new InvalidValueException("limit", "reaction_users_limit", "The limit must be 1 to 100.");
        }
        return requested;
    }
}
