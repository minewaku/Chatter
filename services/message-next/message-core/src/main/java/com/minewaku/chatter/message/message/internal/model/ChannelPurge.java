package com.minewaku.chatter.message.message.internal.model;

import com.minewaku.chatter.message.shared.model.ChannelId;
import java.time.Instant;
import java.util.Objects;

/**
 * A deleted channel whose files and messages still have to be removed. {@code channelCreatedAt} bounds the message
 * partitions to remove. {@code deleteAfter} leaves sends that were already under way when the channel was deleted the
 * time to finish, so none of them writes into a channel that was already purged.
 */
public record ChannelPurge(ChannelId channelId, Instant channelCreatedAt, Instant deleteAfter) {

    public ChannelPurge {
        Objects.requireNonNull(channelId, "channel id must not be null");
        Objects.requireNonNull(channelCreatedAt, "channel created at must not be null");
        Objects.requireNonNull(deleteAfter, "delete after must not be null");
    }
}
