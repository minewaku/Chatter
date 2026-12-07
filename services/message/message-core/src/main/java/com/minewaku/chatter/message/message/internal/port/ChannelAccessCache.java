package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;

/**
 * Access that {@link ChannelMembership} may remember, and what makes it forget. It starts suspended: nothing is
 * remembered until {@link #resume()}, which is called once every membership change is sure to be announced.
 */
public interface ChannelAccessCache {

    void forgetMember(GuildId guildId, UserId userId);

    void forgetChannel(ChannelId channelId);

    void forgetGuild(GuildId guildId);

    /** Forgets everything and remembers nothing until {@link #resume()}. */
    void suspend();

    void resume();
}
