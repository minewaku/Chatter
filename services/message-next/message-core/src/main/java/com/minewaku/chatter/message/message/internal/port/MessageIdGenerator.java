package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.message.internal.model.MessageId;
import java.time.Instant;

/** Hands out message ids in time order: a later call gives a larger id. */
public interface MessageIdGenerator {

    MessageId next();

    /** The moment the message with this id was sent, as carried inside the id. */
    Instant timeOf(MessageId id);
}
