package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.shared.model.ChannelId;
import java.time.Instant;
import java.util.Optional;

/** The store of messages (ScyllaDB). Every call is a single-partition operation addressed by channel and id. */
public interface MessageLog {

    /** Writes the message whole. Writing the same id again replaces it, so a repeated write is harmless. */
    void append(Message message);

    Optional<Message> find(ChannelId channelId, MessageId messageId);

    /** Removes the message. Removing one that is gone is not an error. */
    void delete(ChannelId channelId, MessageId messageId);

    /**
     * Removes every message of a channel that no longer exists, sent from {@code since} (the channel's creation) up to
     * {@code until}. Safe to repeat.
     */
    void deleteAllIn(ChannelId channelId, Instant since, Instant until);
}
