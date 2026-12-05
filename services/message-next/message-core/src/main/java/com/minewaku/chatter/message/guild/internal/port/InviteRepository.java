package com.minewaku.chatter.message.guild.internal.port;

import com.minewaku.chatter.message.guild.internal.model.Invite;
import com.minewaku.chatter.message.guild.internal.model.InviteCode;
import com.minewaku.chatter.message.shared.model.GuildId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface InviteRepository {

    /** False when the code is already taken; nothing is written then. */
    boolean insert(Invite invite);

    Optional<Invite> find(InviteCode code);

    /** Newest first. */
    List<Invite> listInvites(GuildId guildId);

    /** False when there was no such invite. */
    boolean delete(InviteCode code);

    /**
     * Counts one use, in one statement, if the invite is neither used up nor expired at {@code now}. False otherwise,
     * also when it does not exist. Two callers racing for the last use cannot both get it.
     */
    boolean use(InviteCode code, Instant now);
}
