package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.shared.model.GuildId;
import java.util.Objects;

/**
 * What a user is in the guild a channel belongs to (research R14, R17). {@code guildId} is null exactly when the role is
 * {@link Role#NONE}: the channel does not exist or the user is not a member.
 */
public record ChannelAccess(GuildId guildId, Role role) {

    public enum Role {
        NONE,
        MEMBER,
        OWNER
    }

    public static final ChannelAccess NONE = new ChannelAccess(null, Role.NONE);

    public ChannelAccess {
        Objects.requireNonNull(role, "role must not be null");
        if ((guildId == null) != (role == Role.NONE)) {
            throw new IllegalArgumentException("a guild id must be given exactly for a member or the owner");
        }
    }

    /** Members and the owner read, post and edit or delete their own messages. */
    public boolean canPost() {
        return role != Role.NONE;
    }

    /** The owner also deletes other members' messages. */
    public boolean isOwner() {
        return role == Role.OWNER;
    }
}
