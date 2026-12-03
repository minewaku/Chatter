package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.Objects;

/**
 * A code that lets someone join a guild. {@code maxUses} is null for an invite with no limit on uses and
 * {@code expiresAt} is null for one that never expires. {@code uses} counts the joins made with it. The model only
 * answers whether the invite could be used; counting a use has to be one atomic write in the store, so that two people
 * racing for the last use cannot both get it.
 */
public record Invite(
        InviteCode code,
        GuildId guildId,
        UserId inviterId,
        Integer maxUses,
        int uses,
        Instant expiresAt,
        Instant createdAt) {

    public Invite {
        Objects.requireNonNull(code, "invite code must not be null");
        Objects.requireNonNull(guildId, "guild id must not be null");
        Objects.requireNonNull(inviterId, "inviter id must not be null");
        Objects.requireNonNull(createdAt, "created at must not be null");
        if (maxUses != null && maxUses <= 0) {
            throw new IllegalArgumentException("max uses must be positive when set");
        }
        if (uses < 0) {
            throw new IllegalArgumentException("uses must not be negative");
        }
        if (maxUses != null && uses > maxUses) {
            throw new IllegalArgumentException("uses must not exceed max uses");
        }
        if (expiresAt != null && !expiresAt.isAfter(createdAt)) {
            throw new IllegalArgumentException("expiry must be after creation");
        }
    }

    public boolean isExpiredAt(Instant now) {
        return expiresAt != null && !now.isBefore(expiresAt);
    }

    public boolean isUsedUp() {
        return maxUses != null && uses >= maxUses;
    }

    public boolean canBeUsedAt(Instant now) {
        return !isExpiredAt(now) && !isUsedUp();
    }
}
