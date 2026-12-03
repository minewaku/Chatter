package com.minewaku.chatter.message.infrastructure.adapter.outbound.channel.purge.jdbc;

import com.minewaku.chatter.message.message.internal.model.ChannelPurge;
import com.minewaku.chatter.message.message.internal.port.repository.ChannelPurgeRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The channels waiting to be purged, in Postgres. */
@Component
public class JdbcChannelPurgeRepository implements ChannelPurgeRepository {

    private final JdbcClient jdbc;

    JdbcChannelPurgeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(ChannelPurge purge) {
        jdbc.sql("""
                        INSERT INTO channel_purge (channel_id, channel_created_at, delete_after, created_at)
                        VALUES (:channelId, :channelCreatedAt, :deleteAfter, now())
                        ON CONFLICT (channel_id) DO NOTHING
                        """)
                .param("channelId", purge.channelId().value())
                .param("channelCreatedAt", time(purge.channelCreatedAt()))
                .param("deleteAfter", time(purge.deleteAfter()))
                .update();
    }

    @Override
    public Optional<ChannelPurge> lockNextDue(Instant now) {
        return jdbc.sql("""
                        SELECT channel_id, channel_created_at, delete_after FROM channel_purge
                        WHERE delete_after <= :now
                        ORDER BY delete_after LIMIT 1 FOR UPDATE SKIP LOCKED
                        """)
                .param("now", time(now))
                .query((rs, rowNum) -> new ChannelPurge(
                        ChannelId.of(rs.getLong("channel_id")),
                        rs.getObject("channel_created_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("delete_after", OffsetDateTime.class).toInstant()))
                .optional();
    }

    @Override
    public void postpone(ChannelId channelId, Instant deleteAfter) {
        jdbc.sql("UPDATE channel_purge SET delete_after = :deleteAfter WHERE channel_id = :channelId")
                .param("deleteAfter", time(deleteAfter))
                .param("channelId", channelId.value())
                .update();
    }

    @Override
    public void delete(ChannelId channelId) {
        jdbc.sql("DELETE FROM channel_purge WHERE channel_id = :channelId")
                .param("channelId", channelId.value())
                .update();
    }

    private static OffsetDateTime time(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
