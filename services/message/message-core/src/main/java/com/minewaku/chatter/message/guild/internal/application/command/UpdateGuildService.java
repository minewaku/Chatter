package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.UpdateGuildUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.application.GuildViews;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildDescription;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildUpdated;
import com.minewaku.chatter.message.guild.internal.model.GuildName;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Nothing is written or announced when the values are already the ones asked for. */
@Service
public class UpdateGuildService implements UpdateGuildUseCase {

    private final GuildAccess access;
    private final GuildRepository guilds;
    private final ChannelRepository channels;
    private final GuildEventPublisher events;
    private final Clock clock;

    public UpdateGuildService(
            GuildAccess access,
            GuildRepository guilds,
            ChannelRepository channels,
            GuildEventPublisher events,
            Clock clock) {
        this.access = access;
        this.guilds = guilds;
        this.channels = channels;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        // validated before the lock, so a bad request never waits for it
        GuildName name = command.name() == null ? null : GuildName.of(command.name());
        GuildDescription description =
                command.description() == null ? null : GuildDescription.of(command.description());

        Guild current = access.lock(GuildId.of(command.guildId()), UserId.of(command.userId()), Action.MANAGE_GUILD);
        Guild updated = current.withDetails(
                name == null ? current.name() : name, description == null ? current.description() : description);
        if (!updated.equals(current)) {
            guilds.update(updated);
            events.publish(new GuildUpdated(updated, clock.instant()));
        }
        return new Result(GuildViews.of(updated, channels.listByGuild(updated.id())));
    }
}
