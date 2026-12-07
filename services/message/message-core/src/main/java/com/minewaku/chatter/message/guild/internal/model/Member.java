package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.Objects;

/** One user's membership of one guild. Being a member is what allows reading and posting in the guild's channels. */
public record Member(GuildId guildId, UserId userId, Instant joinedAt) {

    public Member {
        Objects.requireNonNull(guildId, "guild id must not be null");
        Objects.requireNonNull(userId, "user id must not be null");
        Objects.requireNonNull(joinedAt, "joined at must not be null");
    }
}
