package com.minewaku.chatter.message.message.internal.port.repository;

import com.minewaku.chatter.message.message.internal.model.Emoji;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.Reaction;
import com.minewaku.chatter.message.message.internal.model.ReactionSummary;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Who reacted to which message with which emoji. Kept apart from the messages, in the same partitions, so a page of
 * history reads its reactions in one go. It does not check that the message exists: callers do, and reactions are
 * only ever read for messages that were found.
 */
public interface ReactionRepository {

    /** Records the reaction. True when it was not there before, false when the user had already reacted so. */
    boolean add(Reaction reaction);

    /** Removes the user's reaction. True when it was there, false when there was nothing to remove. */
    boolean remove(ChannelId channelId, MessageId messageId, Emoji emoji, UserId userId);

    /** The different emoji the message carries, in no particular order. */
    List<Emoji> emojiOf(ChannelId channelId, MessageId messageId);

    /**
     * The reactions of each message in {@code messageIds} as {@code viewer} sees them, each list in the order of each
     * emoji's first reaction. A message nobody reacted to is missing from the map.
     */
    Map<MessageId, List<ReactionSummary>> summaries(
            ChannelId channelId, Collection<MessageId> messageIds, UserId viewer);

    /** Up to {@code limit} users who reacted with {@code emoji}, by user id, after {@code exclusiveAfter} if not null. */
    List<UserId> users(ChannelId channelId, MessageId messageId, Emoji emoji, UserId exclusiveAfter, int limit);

    /** Removes every reaction to the message. Safe to repeat. */
    void deleteFor(ChannelId channelId, MessageId messageId);

    /**
     * Removes every reaction in a channel that no longer exists, to messages sent from {@code since} (the channel's
     * creation) up to {@code until}. Safe to repeat.
     */
    void deleteAllIn(ChannelId channelId, Instant since, Instant until);
}
