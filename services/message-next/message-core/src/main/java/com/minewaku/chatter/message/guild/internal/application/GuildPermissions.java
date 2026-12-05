package com.minewaku.chatter.message.guild.internal.application;

import com.minewaku.chatter.message.guild.internal.model.GuildRole;

/**
 * The one place that says who may do what in a guild (research R14). Adding a role later is a change here and a
 * migration, nothing else.
 */
public final class GuildPermissions {

    public enum Action {
        /** See the guild, its channels and members; read and post messages. */
        VIEW,
        /** Rename, describe, set the icon, delete the guild, transfer ownership. */
        MANAGE_GUILD,
        /** Create, rename and delete channels. */
        MANAGE_CHANNELS,
        /** Create, list and revoke invites. */
        MANAGE_INVITES,
        /** Kick, ban and unban, list bans. */
        MANAGE_MEMBERS
    }

    private GuildPermissions() {}

    public static boolean allows(GuildRole role, Action action) {
        return switch (role) {
            case NONE -> false;
            case MEMBER -> action == Action.VIEW;
            case OWNER -> true;
        };
    }
}
