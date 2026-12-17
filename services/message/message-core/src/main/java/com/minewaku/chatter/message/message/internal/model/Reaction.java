package com.minewaku.chatter.message.message.internal.model;

import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.Objects;

/** One user's reaction with one emoji to one message. A user reacts with a given emoji at most once per message. */
public record Reaction(ChannelId channelId, MessageId messageId, Emoji emoji, UserId userId, Instant reactedAt) {

    public Reaction {
        Objects.requireNonNull(channelId, "channel id must not be null");
        Objects.requireNonNull(messageId, "message id must not be null");
        Objects.requireNonNull(emoji, "emoji must not be null");
        Objects.requireNonNull(userId, "user id must not be null");
        Objects.requireNonNull(reactedAt, "reacted at must not be null");
    }
}
