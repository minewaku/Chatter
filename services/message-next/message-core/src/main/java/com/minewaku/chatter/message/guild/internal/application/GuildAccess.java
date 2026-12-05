package com.minewaku.chatter.message.guild.internal.application;

import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException.Reason;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildRole;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.guild.internal.port.MemberRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Loads a guild for a caller and applies {@link GuildPermissions}. A guild that does not exist is refused like one the
 * caller is not a member of, so ids reveal nothing.
 */
@Component
public class GuildAccess {

    private final GuildRepository guilds;
    private final MemberRepository members;

    public GuildAccess(GuildRepository guilds, MemberRepository members) {
        this.guilds = guilds;
        this.members = members;
    }

    /** For reads: no lock. */
    public Guild read(GuildId guildId, UserId userId, Action action) {
        return check(guilds.find(guildId), userId, action);
    }

    /** For writes: the guild row stays locked until the transaction ends, so the answer holds until then. */
    public Guild lock(GuildId guildId, UserId userId, Action action) {
        return check(guilds.lock(guildId), userId, action);
    }

    public GuildRole roleOf(Guild guild, UserId userId) {
        return GuildRole.of(guild, userId, !guild.isOwnedBy(userId) && members.exists(guild.id(), userId));
    }

    private Guild check(Optional<Guild> found, UserId userId, Action action) {
        Guild guild = found.orElseThrow(() -> new GuildAccessDeniedException(Reason.NOT_A_MEMBER));
        GuildRole role = roleOf(guild, userId);
        if (GuildPermissions.allows(role, action)) {
            return guild;
        }
        throw new GuildAccessDeniedException(role == GuildRole.NONE ? Reason.NOT_A_MEMBER : Reason.NOT_THE_OWNER);
    }
}
