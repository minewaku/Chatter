package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;

/**
 * Who may post in a channel. The adapter resolves the guild from the channel itself, never from a value the client
 * sent, and may answer from a cache.
 */
public interface ChannelMembership {

    /** False also when the channel does not exist. */
    boolean canPost(UserId userId, ChannelId channelId);
}
