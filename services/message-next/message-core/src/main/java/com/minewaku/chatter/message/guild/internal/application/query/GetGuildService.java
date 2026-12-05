package com.minewaku.chatter.message.guild.internal.application.query;

import com.minewaku.chatter.message.guild.api.query.GetGuildUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.application.GuildViews;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import org.springframework.stereotype.Service;

@Service
public class GetGuildService implements GetGuildUseCase {

    private final GuildAccess access;
    private final ChannelRepository channels;

    public GetGuildService(GuildAccess access, ChannelRepository channels) {
        this.access = access;
        this.channels = channels;
    }

    @Override
    public Result handle(Query query) {
        Guild guild = access.read(GuildId.of(query.guildId()), UserId.of(query.userId()), Action.VIEW);
        return new Result(GuildViews.of(guild, channels.listByGuild(guild.id())));
    }
}
