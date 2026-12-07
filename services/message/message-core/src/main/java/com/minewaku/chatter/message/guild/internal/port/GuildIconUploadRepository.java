package com.minewaku.chatter.message.guild.internal.port;

import com.minewaku.chatter.message.guild.internal.model.GuildIconUpload;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.ImageId;
import java.time.Instant;
import java.util.Optional;

/**
 * The guild icon ledger (research R18). Rows outlive their guild, so the files of a deleted guild are still swept. No
 * write ever makes a row due before its {@code ticketClosedAt}.
 */
public interface GuildIconUploadRepository {

    void insert(GuildIconUpload upload);

    /** The pending ticket for this guild and image. */
    Optional<GuildIconUpload> findPending(GuildId guildId, ImageId imageId);

    /** Like {@link #findPending}, locking the row until the transaction ends. */
    Optional<GuildIconUpload> lockPending(GuildId guildId, ImageId imageId);

    /**
     * The file became the guild's icon: the row stops being pending and stays until its ticket is closed, when the
     * sweeper finds the guild holding it and removes only the row.
     */
    void markCurrent(ImageId imageId);

    /** A refused file: no longer pending; deleted once its ticket is closed. */
    void discard(ImageId imageId);

    /** Every pending ticket of the guild: none can become its icon any more. */
    void discardPendingOf(GuildId guildId);

    /**
     * The guild's former icon: due at {@code now}, or when its ticket closes if that is later. Writes a row when there
     * is none (the ticket was closed then).
     */
    void retire(GuildId guildId, ImageId imageId, Instant now);

    /** The next due row, locked; rows locked by another worker are skipped. Must run in a transaction. */
    Optional<GuildIconUpload> lockNextDue(Instant now);

    void postpone(ImageId imageId, Instant deleteAfter);

    void delete(ImageId imageId);
}
