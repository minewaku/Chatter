package com.minewaku.chatter.message.infrastructure.adapter.outbound.channel.membership.jdbc;

import com.minewaku.chatter.message.infrastructure.adapter.outbound.channel.membership.jdbc.AccessMemory.Key;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess.Role;
import com.minewaku.chatter.message.message.internal.port.ChannelAccessCache;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Membership read from the guild context's tables, which live in the same schema, with the answers that let a user in
 * remembered for a while (research R19). The guild comes from the channel row, never from the request, so naming
 * another guild's channel cannot pass. One indexed query per lookup (channel by id, its guild by id, the member row by
 * primary key).
 *
 * <p>Nothing is remembered until the realtime feed reads the guild context's announcements ({@link #resume()}); they
 * make the memory forget a member who left or was removed, an owner who changed, a deleted channel or guild. The
 * time limit only bounds how long a missed announcement can matter.
 */
@Component
public class JdbcChannelMembership implements ChannelMembership, ChannelAccessCache {

    private final JdbcClient jdbc;
    private final AccessMemory memory;

    JdbcChannelMembership(
            JdbcClient jdbc,
            @Value("${message.membership-cache.ttl:PT5M}") String ttl,
            @Value("${message.membership-cache.max-entries:100000}") String maxEntries) {
        this.jdbc = jdbc;
        this.memory = new AccessMemory(
                DurationStyle.detectAndParse(ttl), Integer.parseInt(maxEntries.strip()), System::nanoTime);
    }

    @Override
    public ChannelAccess accessOf(UserId userId, ChannelId channelId) {
        return memory.get(new Key(userId.value(), channelId.value()), () -> read(userId, channelId));
    }

    @Override
    public void forgetMember(GuildId guildId, UserId userId) {
        memory.forget((key, access) -> key.userId() == userId.value() && guildId.equals(access.guildId()));
    }

    @Override
    public void forgetChannel(ChannelId channelId) {
        memory.forget((key, access) -> key.channelId() == channelId.value());
    }

    @Override
    public void forgetGuild(GuildId guildId) {
        memory.forget((key, access) -> guildId.equals(access.guildId()));
    }

    @Override
    public void suspend() {
        memory.disable();
    }

    @Override
    public void resume() {
        memory.enable();
    }

    private ChannelAccess read(UserId userId, ChannelId channelId) {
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
