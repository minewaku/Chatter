package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.DeleteGuildUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildDeleted;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildEvents;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.message.api.command.RequestChannelPurgeUseCase;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Queues every channel for purge, deletes the guild (channels, members, invites and bans go with it) and announces it,
 * all in one transaction (research R11, R17): a crash cannot delete the guild and lose the purge.
 */
@Service
public class DeleteGuildService implements DeleteGuildUseCase {

    private final GuildAccess access;
    private final GuildRepository guilds;
    private final ChannelRepository channels;
    private final RequestChannelPurgeUseCase purge;
    private final GuildEvents events;
    private final Clock clock;

    public DeleteGuildService(
            GuildAccess access,
            GuildRepository guilds,
            ChannelRepository channels,
            RequestChannelPurgeUseCase purge,
            GuildEvents events,
            Clock clock) {
        this.access = access;
        this.guilds = guilds;
        this.channels = channels;
        this.purge = purge;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        Guild guild = access.lock(GuildId.of(command.guildId()), UserId.of(command.userId()), Action.MANAGE_GUILD);
        for (Channel channel : channels.listByGuild(guild.id())) {
            purge.handle(new RequestChannelPurgeUseCase.Command(channel.id().value(), channel.createdAt()));
        }
        guilds.delete(guild.id());
        events.publish(new GuildDeleted(guild.id(), clock.instant()));
        return new Result();
    }
}
