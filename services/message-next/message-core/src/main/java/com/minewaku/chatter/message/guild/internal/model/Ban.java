package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.Objects;

/** A user kept out of a guild. {@code reason} is null when none was given. */
public record Ban(GuildId guildId, UserId userId, UserId bannedBy, BanReason reason, Instant bannedAt) {

    public Ban {
        Objects.requireNonNull(guildId, "guild id must not be null");
        Objects.requireNonNull(userId, "user id must not be null");
        Objects.requireNonNull(bannedBy, "banned by must not be null");
        Objects.requireNonNull(bannedAt, "banned at must not be null");
    }
}
