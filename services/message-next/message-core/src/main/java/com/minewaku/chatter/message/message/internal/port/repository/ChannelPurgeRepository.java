package com.minewaku.chatter.message.message.internal.port.repository;

import com.minewaku.chatter.message.message.internal.model.ChannelPurge;
import com.minewaku.chatter.message.shared.model.ChannelId;
import java.time.Instant;
import java.util.Optional;

/** The channels waiting to be purged. A row is written in the transaction that deletes the channel. */
public interface ChannelPurgeRepository {

    /** Adds the channel. Adding one that is already waiting keeps the earlier row. */
    void insert(ChannelPurge purge);

    /**
     * Takes the oldest due row that no other worker holds, locking it until the surrounding transaction ends. Must be
     * called inside a transaction.
     */
    Optional<ChannelPurge> lockNextDue(Instant now);

    void postpone(ChannelId channelId, Instant deleteAfter);

    void delete(ChannelId channelId);
}
