package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.LeaveGuildUseCase;
import com.minewaku.chatter.message.guild.api.exception.OwnerCannotLeaveException;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.MemberRemoved;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.RemovalReason;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.guild.internal.port.MemberRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeaveGuildService implements LeaveGuildUseCase {

    private final GuildAccess access;
    private final MemberRepository members;
    private final GuildEventPublisher events;
    private final Clock clock;

    public LeaveGuildService(GuildAccess access, MemberRepository members, GuildEventPublisher events, Clock clock) {
        this.access = access;
        this.members = members;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        UserId userId = UserId.of(command.userId());
        Guild guild = access.lock(GuildId.of(command.guildId()), userId, Action.VIEW);
        if (guild.isOwnedBy(userId)) {
            throw new OwnerCannotLeaveException();
        }
        members.delete(guild.id(), userId);
        events.publish(new MemberRemoved(guild.id(), userId, RemovalReason.LEFT, clock.instant()));
        return new Result();
    }
}
