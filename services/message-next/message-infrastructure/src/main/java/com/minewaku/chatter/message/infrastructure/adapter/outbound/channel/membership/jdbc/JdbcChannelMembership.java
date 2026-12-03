package com.minewaku.chatter.message.infrastructure.adapter.outbound.channel.membership.jdbc;

import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Membership read straight from the guild context's tables, which live in the same schema. The guild comes from the
 * channel row, never from the request, so naming another guild's channel cannot pass. One indexed lookup per call; a
 * cache can sit in front of it once the guild context announces membership changes.
 */
@Component
public class JdbcChannelMembership implements ChannelMembership {

    private final JdbcClient jdbc;

    JdbcChannelMembership(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean canPost(UserId userId, ChannelId channelId) {
        return jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM channel c
                            JOIN member m ON m.guild_id = c.guild_id
                            WHERE c.id = :channelId AND m.user_id = :userId)
                        """)
                .param("channelId", channelId.value())
                .param("userId", userId.value())
                .query(Boolean.class)
                .single();
    }
}
