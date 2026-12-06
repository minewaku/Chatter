package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.BanMemberUseCase;
import com.minewaku.chatter.message.guild.api.exception.OwnerProtectedException;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.model.Ban;
import com.minewaku.chatter.message.guild.internal.model.BanReason;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.MemberRemoved;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.RemovalReason;
import com.minewaku.chatter.message.guild.internal.port.BanRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.guild.internal.port.MemberRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The ban and the removal of the membership are one transaction under the guild lock, so a join racing the ban either
 * finishes first (and is removed here) or sees the ban. The banned user's messages are kept.
 */
@Service
public class BanMemberService implements BanMemberUseCase {

    private final GuildAccess access;
    private final MemberRepository members;
    private final BanRepository bans;
    private final GuildEventPublisher events;
    private final Clock clock;

    public BanMemberService(
            GuildAccess access, MemberRepository members, BanRepository bans, GuildEventPublisher events, Clock clock) {
        this.access = access;
        this.members = members;
        this.bans = bans;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        BanReason reason = BanReason.ofNullable(command.reason());
        UserId callerId = UserId.of(command.userId());
        UserId targetId = UserId.of(command.targetId());
        Guild guild = access.lock(GuildId.of(command.guildId()), callerId, Action.MANAGE_MEMBERS);
        if (guild.isOwnedBy(targetId)) {
            throw new OwnerProtectedException();
        }
        Instant now = clock.instant();
        bans.save(new Ban(guild.id(), targetId, callerId, reason, now));
        boolean removed = members.delete(guild.id(), targetId);
        if (removed) {
            events.publish(new MemberRemoved(guild.id(), targetId, RemovalReason.BANNED, now));
        }
        return new Result(removed);
    }
}
