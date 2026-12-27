package com.minewaku.chatter.message.message.internal.port.repository;

import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.shared.model.ChannelId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** The store of messages (ScyllaDB). Every call is a single-partition operation addressed by channel and id. */
public interface MessageRepository {

    /** Writes the message whole. Writing the same id again replaces it, so a repeated write is harmless. */
    void save(Message message);

    Optional<Message> find(ChannelId channelId, MessageId messageId);

    /**
     * Up to {@code limit} messages older than {@code exclusiveUpper}, newest first. A null {@code exclusiveUpper} starts
     * from the newest message of the channel.
     */
    List<Message> readBefore(ChannelId channelId, MessageId exclusiveUpper, int limit);

    /** Up to {@code limit} messages newer than {@code exclusiveLower}, the ones right after it, newest first. */
    List<Message> readAfter(ChannelId channelId, MessageId exclusiveLower, int limit);

    /** Removes the message. Removing one that is gone is not an error. */
    void delete(ChannelId channelId, MessageId messageId);

    /**
     * Removes every message of a channel that no longer exists, sent from {@code since} (the channel's creation) up to
     * {@code until}. Safe to repeat.
     */
    void deleteAllIn(ChannelId channelId, Instant since, Instant until);
}
