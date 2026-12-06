package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.TransferOwnershipUseCase;
import com.minewaku.chatter.message.guild.api.exception.NotAMemberException;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.OwnershipTransferred;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.guild.internal.port.MemberRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Membership of the new owner is checked under the guild lock, so they cannot leave or be removed in between. Handing
 * the guild to its owner changes nothing.
 */
@Service
public class TransferOwnershipService implements TransferOwnershipUseCase {

    private final GuildAccess access;
    private final GuildRepository guilds;
    private final MemberRepository members;
    private final GuildEventPublisher events;
    private final Clock clock;

    public TransferOwnershipService(
            GuildAccess access,
            GuildRepository guilds,
            MemberRepository members,
            GuildEventPublisher events,
            Clock clock) {
        this.access = access;
        this.guilds = guilds;
        this.members = members;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        UserId newOwnerId = UserId.of(command.newOwnerId());
        Guild guild = access.lock(GuildId.of(command.guildId()), UserId.of(command.userId()), Action.MANAGE_GUILD);
        if (guild.isOwnedBy(newOwnerId)) {
            return new Result();
        }
        if (!members.exists(guild.id(), newOwnerId)) {
            throw new NotAMemberException();
        }
        Guild transferred = guild.withOwner(newOwnerId);
        guilds.update(transferred);
        events.publish(new OwnershipTransferred(transferred, guild.ownerId(), clock.instant()));
        return new Result();
    }
}
