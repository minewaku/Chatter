package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.KickMemberUseCase;
import com.minewaku.chatter.message.guild.api.exception.OwnerProtectedException;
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
public class KickMemberService implements KickMemberUseCase {

    private final GuildAccess access;
    private final MemberRepository members;
    private final GuildEventPublisher events;
    private final Clock clock;

    public KickMemberService(GuildAccess access, MemberRepository members, GuildEventPublisher events, Clock clock) {
        this.access = access;
        this.members = members;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        UserId targetId = UserId.of(command.targetId());
        Guild guild = access.lock(GuildId.of(command.guildId()), UserId.of(command.userId()), Action.MANAGE_MEMBERS);
        if (guild.isOwnedBy(targetId)) {
            throw new OwnerProtectedException();
        }
        boolean removed = members.delete(guild.id(), targetId);
        if (removed) {
            events.publish(new MemberRemoved(guild.id(), targetId, RemovalReason.KICKED, clock.instant()));
        }
        return new Result(removed);
    }
}
