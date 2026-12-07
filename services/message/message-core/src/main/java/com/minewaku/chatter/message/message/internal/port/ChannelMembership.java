package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;

/**
 * Who may do what in a channel. The adapter resolves the guild from the channel itself, never from a value the client
 * sent, and may answer from a cache.
 */
public interface ChannelMembership {

    /** {@link ChannelAccess#NONE} also when the channel does not exist. */
    ChannelAccess accessOf(UserId userId, ChannelId channelId);

    /** False also when the channel does not exist. */
    default boolean canPost(UserId userId, ChannelId channelId) {
        return accessOf(userId, channelId).canPost();
    }
}
