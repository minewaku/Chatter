package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.message.internal.model.Emoji;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.Reaction;
import com.minewaku.chatter.message.message.internal.model.SendNonce;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;

/**
 * Announces message changes for the realtime fan-out (research R16), which sends each one to the members of
 * {@code guildId}. Best effort: the message store is the commit point, and a client that missed an announcement catches
 * up by reading history after its last seen id, and reactions by reloading the page it shows.
 */
public interface MessageEventPublisher {

    /** {@code nonce} is the sender's, so its client can match the pending message; null when it sent none. */
    void created(GuildId guildId, Message message, SendNonce nonce);

    void edited(GuildId guildId, Message message);

    void deleted(GuildId guildId, ChannelId channelId, MessageId messageId);

    void reactionAdded(GuildId guildId, Reaction reaction);

    void reactionRemoved(GuildId guildId, ChannelId channelId, MessageId messageId, Emoji emoji, UserId userId);
}
