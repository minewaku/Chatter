package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.SendNonce;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.util.Optional;

/** Remembers, for a short time, which message a client nonce was sent as. */
public interface SendDeduplication {

    /**
     * Atomically reserves {@code (channelId, authorId, nonce)} for {@code candidate}. Returns the message id an earlier
     * request already reserved, or empty when {@code candidate} is now the reserved one.
     */
    Optional<MessageId> reserve(ChannelId channelId, UserId authorId, SendNonce nonce, MessageId candidate);
}
