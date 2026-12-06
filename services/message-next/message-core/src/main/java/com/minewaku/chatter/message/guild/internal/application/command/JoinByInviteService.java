package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.JoinByInviteUseCase;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.exception.InviteNotFoundException;
import com.minewaku.chatter.message.guild.api.exception.InviteUnusableException;
import com.minewaku.chatter.message.guild.api.exception.InviteUnusableException.Reason;
import com.minewaku.chatter.message.guild.internal.application.GuildViews;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.MemberAdded;
import com.minewaku.chatter.message.guild.internal.model.Invite;
import com.minewaku.chatter.message.guild.internal.model.InviteCode;
import com.minewaku.chatter.message.guild.internal.model.Member;
import com.minewaku.chatter.message.guild.internal.port.BanRepository;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.guild.internal.port.InviteRepository;
import com.minewaku.chatter.message.guild.internal.port.MemberRepository;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs under the guild lock (research R17), so a join cannot interleave with a ban of the same user. The use is counted
 * in one conditional statement, so the last use goes to exactly one caller.
 */
@Service
public class JoinByInviteService implements JoinByInviteUseCase {

    private final InviteRepository invites;
    private final GuildRepository guilds;
    private final MemberRepository members;
    private final ChannelRepository channels;
    private final BanRepository bans;
    private final GuildEventPublisher events;
    private final Clock clock;

    public JoinByInviteService(
            InviteRepository invites,
            GuildRepository guilds,
            MemberRepository members,
            ChannelRepository channels,
            BanRepository bans,
            GuildEventPublisher events,
            Clock clock) {
        this.invites = invites;
        this.guilds = guilds;
        this.members = members;
        this.channels = channels;
        this.bans = bans;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        InviteCode code = InviteCode.of(command.code());
        UserId userId = UserId.of(command.userId());
        Invite invite = invites.find(code).orElseThrow(InviteNotFoundException::new);
        Guild guild = guilds.lock(invite.guildId()).orElseThrow(InviteNotFoundException::new);

        if (members.exists(guild.id(), userId)) {
            return new Result(GuildViews.of(guild, channels.listByGuild(guild.id())), false);
        }
        if (bans.isBanned(guild.id(), userId)) {
            throw new GuildAccessDeniedException(GuildAccessDeniedException.Reason.BANNED);
        }
        Instant now = clock.instant();
        if (!invites.use(code, now)) {
            Invite current = invites.find(code).orElseThrow(InviteNotFoundException::new);
            throw new InviteUnusableException(current.isExpiredAt(now) ? Reason.EXPIRED : Reason.USED_UP);
        }
        Member member = new Member(guild.id(), userId, now);
        members.insert(member);
        events.publish(new MemberAdded(member, now));
        return new Result(GuildViews.of(guild, channels.listByGuild(guild.id())), true);
    }
}
