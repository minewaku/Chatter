package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.RemoveGuildIconUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildUpdated;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.guild.internal.port.GuildIconUploadRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The file is retired in the ledger in the same transaction; the sweeper deletes it. */
@Service
public class RemoveGuildIconService implements RemoveGuildIconUseCase {

    private final GuildAccess access;
    private final GuildRepository guilds;
    private final GuildIconUploadRepository uploads;
    private final GuildEventPublisher events;
    private final Clock clock;

    public RemoveGuildIconService(
            GuildAccess access,
            GuildRepository guilds,
            GuildIconUploadRepository uploads,
            GuildEventPublisher events,
            Clock clock) {
        this.access = access;
        this.guilds = guilds;
        this.uploads = uploads;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        Guild guild = access.lock(GuildId.of(command.guildId()), UserId.of(command.userId()), Action.MANAGE_GUILD);
        if (guild.icon() == null) {
            return new Result(false);
        }
        Instant now = clock.instant();
        uploads.retire(guild.id(), guild.icon(), now);
        Guild updated = guild.withIcon(null);
        guilds.update(updated);
        events.publish(new GuildUpdated(updated, now));
        return new Result(true);
    }
}
