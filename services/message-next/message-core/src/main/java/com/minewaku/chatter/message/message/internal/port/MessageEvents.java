package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.shared.model.ChannelId;

/**
 * Announces message changes for fan-out. Best effort: the message store is the commit point, and a client that missed
 * an announcement catches up by reading history after its last seen id.
 */
public interface MessageEvents {

    void created(Message message);

    void edited(Message message);

    void deleted(ChannelId channelId, MessageId messageId);
}
