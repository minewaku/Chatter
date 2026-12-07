package com.minewaku.chatter.message.guild.internal.port;

import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.util.List;
import java.util.Optional;

/** Guild rows. Every write is one statement; there is no load-modify-save with versions (research R2). */
public interface GuildRepository {

    void insert(Guild guild);

    Optional<Guild> find(GuildId id);

    /**
     * Reads the guild and locks its row until the transaction ends. Every change of membership or ownership, and every
     * owner-only change, takes this lock first, so they run one at a time per guild (research R17). Must run inside a
     * transaction.
     */
    Optional<Guild> lock(GuildId id);

    /** Writes name, description, icon and owner. */
    void update(Guild guild);

    /** Deletes the guild; its channels, members, invites and bans go with it. */
    void delete(GuildId id);

    /** The guilds {@code userId} is a member of, oldest first. */
    List<Guild> listForMember(UserId userId);
}
