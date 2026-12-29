package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;

/**
 * What makes {@link ChannelMembership} forget access it remembers. Access is also forgotten after a short while, which
 * bounds how long a change that was announced late, or not at all, can matter.
 */
public interface ChannelAccessCache {

    void forgetMember(GuildId guildId, UserId userId);

    void forgetChannel(ChannelId channelId);

    void forgetGuild(GuildId guildId);

    void forgetAll();
}
