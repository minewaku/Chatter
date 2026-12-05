package com.minewaku.chatter.message.guild.internal.application;

import com.minewaku.chatter.message.guild.api.view.BanView;
import com.minewaku.chatter.message.guild.api.view.ChannelView;
import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.guild.api.view.InviteView;
import com.minewaku.chatter.message.guild.api.view.MemberView;
import com.minewaku.chatter.message.guild.internal.model.Ban;
import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.Invite;
import com.minewaku.chatter.message.guild.internal.model.Member;
import java.util.List;

/** Turns models into the views the api returns. */
public final class GuildViews {

    private GuildViews() {}

    public static GuildView of(Guild guild, List<Channel> channels) {
        return new GuildView(
                guild.id().value(),
                guild.ownerId().value(),
                guild.name().value(),
                guild.description().value(),
                guild.icon() == null ? null : guild.icon().value().toString(),
                guild.createdAt(),
                channels.stream().map(GuildViews::of).toList());
    }

    public static ChannelView of(Channel channel) {
        return new ChannelView(
                channel.id().value(),
                channel.guildId().value(),
                channel.name().value(),
                channel.topic().value(),
                channel.createdAt());
    }

    public static InviteView of(Invite invite) {
        return new InviteView(
                invite.code().value(),
                invite.guildId().value(),
                invite.inviterId().value(),
                invite.maxUses(),
                invite.uses(),
                invite.expiresAt(),
                invite.createdAt());
    }

    public static MemberView of(Member member, Guild guild) {
        return new MemberView(member.userId().value(), member.joinedAt(), guild.isOwnedBy(member.userId()));
    }

    public static BanView of(Ban ban) {
        return new BanView(
                ban.userId().value(),
                ban.reason() == null ? null : ban.reason().value(),
                ban.bannedBy().value(),
                ban.bannedAt());
    }
}
