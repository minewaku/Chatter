package com.minewaku.chatter.message.guild.internal.application;

import com.minewaku.chatter.message.guild.internal.model.Ban;
import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent;
import com.minewaku.chatter.message.guild.internal.model.Invite;
import com.minewaku.chatter.message.guild.internal.model.InviteCode;
import com.minewaku.chatter.message.guild.internal.model.Member;
import com.minewaku.chatter.message.guild.internal.port.BanRepository;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.guild.internal.port.InviteRepository;
import com.minewaku.chatter.message.guild.internal.port.MemberRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/** The guild tables and the outbox in memory, with the cascades of the real schema. */
public class FakeGuildStore
        implements GuildRepository,
                ChannelRepository,
                MemberRepository,
                InviteRepository,
                BanRepository,
                GuildEventPublisher {

    public final Map<GuildId, Guild> guilds = new LinkedHashMap<>();
    public final Map<ChannelId, Channel> channels = new LinkedHashMap<>();
    public final List<Member> members = new ArrayList<>();
    public final Map<InviteCode, Invite> invites = new LinkedHashMap<>();
    public final List<Ban> bans = new ArrayList<>();
    public final List<GuildEvent> events = new ArrayList<>();
    public final List<GuildId> locked = new ArrayList<>();
    private final AtomicLong ids = new AtomicLong(1000);

    public long nextId() {
        return ids.incrementAndGet();
    }

    // guilds

    @Override
    public void insert(Guild guild) {
        guilds.put(guild.id(), guild);
    }

    @Override
    public Optional<Guild> find(GuildId id) {
        return Optional.ofNullable(guilds.get(id));
    }

    @Override
    public Optional<Guild> lock(GuildId id) {
        locked.add(id);
        return find(id);
    }

    @Override
    public void update(Guild guild) {
        guilds.replace(guild.id(), guild);
    }

    @Override
    public void delete(GuildId id) {
        guilds.remove(id);
        channels.values().removeIf(channel -> channel.guildId().equals(id));
        members.removeIf(member -> member.guildId().equals(id));
        invites.values().removeIf(invite -> invite.guildId().equals(id));
        bans.removeIf(ban -> ban.guildId().equals(id));
    }

    @Override
    public List<Guild> listForMember(UserId userId) {
        return guilds.values().stream()
                .filter(guild -> exists(guild.id(), userId))
                .sorted(Comparator.comparingLong(guild -> guild.id().value()))
                .toList();
    }

    // channels

    @Override
    public void insert(Channel channel) {
        channels.put(channel.id(), channel);
    }

    @Override
    public Optional<Channel> find(ChannelId id) {
        return Optional.ofNullable(channels.get(id));
    }

    @Override
    public void update(Channel channel) {
        channels.replace(channel.id(), channel);
    }

    @Override
    public void delete(ChannelId id) {
        channels.remove(id);
    }

    @Override
    public List<Channel> listByGuild(GuildId guildId) {
        return listByGuilds(List.of(guildId));
    }

    @Override
    public List<Channel> listByGuilds(Collection<GuildId> guildIds) {
        return channels.values().stream()
                .filter(channel -> guildIds.contains(channel.guildId()))
                .sorted(Comparator.comparingLong((Channel channel) -> channel.guildId().value())
                        .thenComparingLong(channel -> channel.id().value()))
                .toList();
    }

    // members

    @Override
    public boolean insert(Member member) {
        if (exists(member.guildId(), member.userId())) {
            return false;
        }
        return members.add(member);
    }

    @Override
    public Optional<Member> find(GuildId guildId, UserId userId) {
        return members.stream()
                .filter(member -> member.guildId().equals(guildId) && member.userId().equals(userId))
                .findFirst();
    }

    @Override
    public boolean delete(GuildId guildId, UserId userId) {
        return members.removeIf(member -> member.guildId().equals(guildId) && member.userId().equals(userId));
    }

    @Override
    public List<Member> page(GuildId guildId, UserId after, int limit) {
        long from = after == null ? 0 : after.value();
        return members.stream()
                .filter(member -> member.guildId().equals(guildId) && member.userId().value() > from)
                .sorted(Comparator.comparingLong(member -> member.userId().value()))
                .limit(limit)
                .toList();
    }

    // invites

    @Override
    public boolean insert(Invite invite) {
        return invites.putIfAbsent(invite.code(), invite) == null;
    }

    @Override
    public Optional<Invite> find(InviteCode code) {
        return Optional.ofNullable(invites.get(code));
    }

    @Override
    public List<Invite> listInvites(GuildId guildId) {
        return invites.values().stream().filter(invite -> invite.guildId().equals(guildId)).toList();
    }

    @Override
    public boolean delete(InviteCode code) {
        return invites.remove(code) != null;
    }

    @Override
    public boolean use(InviteCode code, Instant now) {
        Invite invite = invites.get(code);
        if (invite == null || !invite.canBeUsedAt(now)) {
            return false;
        }
        invites.put(code, new Invite(
                code,
                invite.guildId(),
                invite.inviterId(),
                invite.maxUses(),
                invite.uses() + 1,
                invite.expiresAt(),
                invite.createdAt()));
        return true;
    }

    // bans

    @Override
    public void save(Ban ban) {
        deleteBan(ban.guildId(), ban.userId());
        bans.add(ban);
    }

    @Override
    public boolean isBanned(GuildId guildId, UserId userId) {
        return bans.stream().anyMatch(ban -> ban.guildId().equals(guildId) && ban.userId().equals(userId));
    }

    @Override
    public boolean deleteBan(GuildId guildId, UserId userId) {
        return bans.removeIf(ban -> ban.guildId().equals(guildId) && ban.userId().equals(userId));
    }

    @Override
    public List<Ban> listBans(GuildId guildId) {
        return bans.stream().filter(ban -> ban.guildId().equals(guildId)).toList().reversed();
    }

    // events

    @Override
    public void publish(GuildEvent event) {
        events.add(event);
    }
}
