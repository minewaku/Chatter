package com.minewaku.chatter.message.guild.internal.application;

import com.minewaku.chatter.message.guild.api.view.ChannelView;
import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import java.util.List;

/** Turns models into the views the api returns. */
public final class GuildViews {

    private GuildViews() {}

    public static GuildView of(Guild guild, List<Channel> channels) {
        return new GuildView(
                guild.id().value(),
                guild.ownerId().value(),
                guild.name().value(),
                guild.description().value(),
                guild.icon() == null ? null : guild.icon().value().toString(),
                guild.createdAt(),
                channels.stream().map(GuildViews::of).toList());
    }

    public static ChannelView of(Channel channel) {
        return new ChannelView(
                channel.id().value(),
                channel.guildId().value(),
                channel.name().value(),
                channel.topic().value(),
                channel.createdAt());
    }
}
