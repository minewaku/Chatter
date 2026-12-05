package com.minewaku.chatter.message.guild.internal.application.query;

import com.minewaku.chatter.message.guild.api.query.ListMyGuildsUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildViews;
import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Two reads whatever the number of guilds: the guilds, then the channels of all of them. */
@Service
public class ListMyGuildsService implements ListMyGuildsUseCase {

    private final GuildRepository guilds;
    private final ChannelRepository channels;

    public ListMyGuildsService(GuildRepository guilds, ChannelRepository channels) {
        this.guilds = guilds;
        this.channels = channels;
    }

    @Override
    public Result handle(Query query) {
        List<Guild> mine = guilds.listForMember(UserId.of(query.userId()));
        if (mine.isEmpty()) {
            return new Result(List.of());
        }
        Map<GuildId, List<Channel>> byGuild = channels.listByGuilds(mine.stream().map(Guild::id).toList()).stream()
                .collect(Collectors.groupingBy(Channel::guildId));
        return new Result(mine.stream()
                .map(guild -> GuildViews.of(guild, byGuild.getOrDefault(guild.id(), List.of())))
                .toList());
    }
}
