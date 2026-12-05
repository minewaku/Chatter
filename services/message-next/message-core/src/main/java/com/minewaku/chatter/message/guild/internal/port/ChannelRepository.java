package com.minewaku.chatter.message.guild.internal.port;

import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ChannelRepository {

    void insert(Channel channel);

    Optional<Channel> find(ChannelId id);

    /** Writes name and topic. */
    void update(Channel channel);

    void delete(ChannelId id);

    /** Oldest first. */
    List<Channel> listByGuild(GuildId guildId);

    /** Oldest first within each guild. */
    List<Channel> listByGuilds(Collection<GuildId> guildIds);
}
