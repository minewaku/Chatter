package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.message.internal.model.MessageId;

/** Hands out message ids in time order: a later call gives a larger id. */
public interface MessageIdGenerator {

    MessageId next();
}
