package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.model.UserId;

/** What a user is in one guild (spec 015 research R14). {@code NONE}: neither the owner nor a member. */
public enum GuildRole {
    NONE,
    MEMBER,
    OWNER;

    public static GuildRole of(Guild guild, UserId userId, boolean member) {
        if (guild.isOwnedBy(userId)) {
            return OWNER;
        }
        return member ? MEMBER : NONE;
    }
}
