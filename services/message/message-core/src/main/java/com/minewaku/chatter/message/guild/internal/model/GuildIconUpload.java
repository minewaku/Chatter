package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.ImageId;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * One row of the guild icon ledger (spec 015 research R18): a storage key that was authorized or retired. Every icon
 * file that can exist has a row until it is deleted, or until it is the guild's icon and its ticket is closed.
 *
 * <ul>
 *   <li>pending ({@code expiresAt} set): a ticket was issued and the file may still arrive;
 *   <li>otherwise the sweeper looks at it once {@code deleteAfter} has passed: the guild's current icon keeps its file
 *       and loses only the row, anything else is deleted.
 * </ul>
 *
 * {@code ticketClosedAt} is the ticket's expiry plus grace, never changed; no row is due before it, because a signed
 * upload cannot be revoked (research R5). It is null only for a row written for a key whose ticket is long closed.
 */
public record GuildIconUpload(
        ImageId imageId, GuildId guildId, Instant expiresAt, Instant ticketClosedAt, Instant deleteAfter) {

    public GuildIconUpload {
        Objects.requireNonNull(imageId, "image id must not be null");
        Objects.requireNonNull(guildId, "guild id must not be null");
        Objects.requireNonNull(deleteAfter, "delete after must not be null");
        if (ticketClosedAt != null && deleteAfter.isBefore(ticketClosedAt)) {
            throw new IllegalArgumentException("a row must never be due before its ticket is closed");
        }
    }

    public static GuildIconUpload issue(
            ImageId imageId, GuildId guildId, Instant now, Duration ticketLifetime, Duration grace) {
        Instant expiresAt = now.plus(ticketLifetime);
        Instant closed = expiresAt.plus(grace);
        return new GuildIconUpload(imageId, guildId, expiresAt, closed, closed);
    }

    public boolean isPending() {
        return expiresAt != null;
    }

    public boolean isExpiredAt(Instant now) {
        return isPending() && !now.isBefore(expiresAt);
    }
}
