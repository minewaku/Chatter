package com.minewaku.chatter.message.guild.internal.port;

import com.minewaku.chatter.message.guild.internal.model.Member;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.util.List;
import java.util.Optional;

public interface MemberRepository {

    /** False when the user already was a member; the existing row is kept as it is. */
    boolean insert(Member member);

    Optional<Member> find(GuildId guildId, UserId userId);

    default boolean exists(GuildId guildId, UserId userId) {
        return find(guildId, userId).isPresent();
    }

    /** False when there was no such member. */
    boolean delete(GuildId guildId, UserId userId);

    /** Members ordered by user id, starting after {@code after} (null for the first page). */
    List<Member> page(GuildId guildId, UserId after, int limit);
}
