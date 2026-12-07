package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.message.internal.model.PresenceStatus;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.Collection;

/**
 * Announces short-lived signals for the realtime fan-out: typing and presence. Best effort, like the message events;
 * nothing is stored, and a client that missed one catches up from the next or from the presence query.
 */
public interface RealtimeSignalPublisher {

    void typingStarted(GuildId guildId, ChannelId channelId, UserId userId, Instant at);

    /** {@code guildIds} are the user's guilds: their members are the ones told. */
    void presenceChanged(UserId userId, PresenceStatus status, Collection<GuildId> guildIds);
}
