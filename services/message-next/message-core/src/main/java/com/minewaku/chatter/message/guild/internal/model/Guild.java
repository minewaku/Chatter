package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.model.ImageId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.Objects;

/**
 * A community of members. {@code ownerId} is the user who created it; the owner is also a {@link Member}.
 * {@code description} is empty and {@code icon} is null until they are set. Channels and members are not part of this
 * record: they refer to the guild by id and are written on their own.
 */
public record Guild(
        GuildId id, UserId ownerId, GuildName name, GuildDescription description, ImageId icon, Instant createdAt) {

    public Guild {
        Objects.requireNonNull(id, "guild id must not be null");
        Objects.requireNonNull(ownerId, "owner id must not be null");
        Objects.requireNonNull(name, "guild name must not be null");
        Objects.requireNonNull(description, "guild description must not be null");
        Objects.requireNonNull(createdAt, "created at must not be null");
    }

    public boolean isOwnedBy(UserId userId) {
        return ownerId.equals(userId);
    }

    public Guild withDetails(GuildName newName, GuildDescription newDescription) {
        return new Guild(id, ownerId, newName, newDescription, icon, createdAt);
    }

    /** {@code newIcon} null removes the icon. */
    public Guild withIcon(ImageId newIcon) {
        return new Guild(id, ownerId, name, description, newIcon, createdAt);
    }

    public Guild withOwner(UserId newOwnerId) {
        return new Guild(id, newOwnerId, name, description, icon, createdAt);
    }
}
