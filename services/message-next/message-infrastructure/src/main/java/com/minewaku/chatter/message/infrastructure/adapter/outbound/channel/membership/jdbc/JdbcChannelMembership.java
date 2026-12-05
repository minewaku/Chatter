package com.minewaku.chatter.message.infrastructure.adapter.outbound.channel.membership.jdbc;

import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess.Role;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Membership read straight from the guild context's tables, which live in the same schema. The guild comes from the
 * channel row, never from the request, so naming another guild's channel cannot pass. One indexed query per call
 * (channel by id, its guild by id, the member row by primary key); a cache can sit in front of it once realtime
 * consumes the guild context's membership events.
 */
@Component
public class JdbcChannelMembership implements ChannelMembership {

    private final JdbcClient jdbc;

    JdbcChannelMembership(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public ChannelAccess accessOf(UserId userId, ChannelId channelId) {
        return jdbc.sql("""
                        SELECT c.guild_id, g.owner_id = :userId AS owner, m.user_id IS NOT NULL AS member
                        FROM channel c
                        JOIN guild g ON g.id = c.guild_id
                        LEFT JOIN member m ON m.guild_id = c.guild_id AND m.user_id = :userId
                        WHERE c.id = :channelId
                        """)
                .param("channelId", channelId.value())
                .param("userId", userId.value())
                .query((rs, rowNum) -> {
                    if (!rs.getBoolean("member")) { // the owner always has a member row too
                        return ChannelAccess.NONE;
                    }
                    Role role = rs.getBoolean("owner") ? Role.OWNER : Role.MEMBER;
                    return new ChannelAccess(GuildId.of(rs.getLong("guild_id")), role);
                })
                .optional()
                .orElse(ChannelAccess.NONE);
    }
}
