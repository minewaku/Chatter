package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException.Reason;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import org.springframework.stereotype.Component;

/**
 * Finds a channel for a change by the owner of its guild. The guild comes from the channel row; the row is read again
 * once the guild is locked, so a channel deleted meanwhile is not changed.
 */
@Component
class ChannelOwnerAccess {

    private final GuildAccess access;
    private final ChannelRepository channels;

    ChannelOwnerAccess(GuildAccess access, ChannelRepository channels) {
        this.access = access;
        this.channels = channels;
    }

    Channel lock(ChannelId channelId, UserId userId) {
        Channel unlocked = channels.find(channelId).orElseThrow(ChannelOwnerAccess::denied);
        access.lock(unlocked.guildId(), userId, Action.MANAGE_CHANNELS);
        return channels.find(channelId).orElseThrow(ChannelOwnerAccess::denied);
    }

    private static GuildAccessDeniedException denied() {
        return new GuildAccessDeniedException(Reason.NOT_A_MEMBER);
    }
}
