package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.icon.jdbc;

import com.minewaku.chatter.message.guild.internal.model.GuildIconUpload;
import com.minewaku.chatter.message.guild.internal.port.GuildIconUploadRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.ImageId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The guild icon ledger in Postgres. Every statement keeps {@code delete_after >= ticket_closed_at}. */
@Component
public class JdbcGuildIconUploadRepository implements GuildIconUploadRepository {

    private static final String COLUMNS = "image_id, guild_id, expires_at, ticket_closed_at, delete_after";

    private final JdbcClient jdbc;

    JdbcGuildIconUploadRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(GuildIconUpload upload) {
        jdbc.sql("""
                        INSERT INTO guild_icon_upload
                            (image_id, guild_id, expires_at, ticket_closed_at, delete_after, created_at)
                        VALUES (:imageId, :guildId, :expiresAt, :ticketClosedAt, :deleteAfter, now())
                        """)
                .param("imageId", upload.imageId().value())
                .param("guildId", upload.guildId().value())
                .param("expiresAt", time(upload.expiresAt()))
                .param("ticketClosedAt", time(upload.ticketClosedAt()))
                .param("deleteAfter", time(upload.deleteAfter()))
                .update();
    }

    @Override
    public Optional<GuildIconUpload> findPending(GuildId guildId, ImageId imageId) {
        return pending(guildId, imageId, "");
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<GuildIconUpload> lockPending(GuildId guildId, ImageId imageId) {
        return pending(guildId, imageId, " FOR UPDATE");
    }

    @Override
    public void markCurrent(ImageId imageId) {
        jdbc.sql("""
                        UPDATE guild_icon_upload
                        SET expires_at = NULL, delete_after = GREATEST(delete_after, ticket_closed_at)
                        WHERE image_id = :imageId
                        """)
                .param("imageId", imageId.value())
                .update();
    }

    @Override
    public void discard(ImageId imageId) {
        jdbc.sql("UPDATE guild_icon_upload SET expires_at = NULL WHERE image_id = :imageId")
                .param("imageId", imageId.value())
                .update();
    }

    @Override
    public void discardPendingOf(GuildId guildId) {
        jdbc.sql("UPDATE guild_icon_upload SET expires_at = NULL WHERE guild_id = :guildId AND expires_at IS NOT NULL")
                .param("guildId", guildId.value())
                .update();
    }

    @Override
    public void retire(GuildId guildId, ImageId imageId, Instant now) {
        jdbc.sql("""
                        INSERT INTO guild_icon_upload
                            (image_id, guild_id, expires_at, ticket_closed_at, delete_after, created_at)
                        VALUES (:imageId, :guildId, NULL, NULL, :now, :now)
                        ON CONFLICT (image_id) DO UPDATE
                        SET expires_at = NULL,
                            delete_after = GREATEST(:now, COALESCE(guild_icon_upload.ticket_closed_at, :now))
                        """)
                .param("imageId", imageId.value())
                .param("guildId", guildId.value())
                .param("now", time(now))
                .update();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<GuildIconUpload> lockNextDue(Instant now) {
        return jdbc.sql("SELECT " + COLUMNS + """
                         FROM guild_icon_upload
                        WHERE delete_after <= :now
                        ORDER BY delete_after LIMIT 1 FOR UPDATE SKIP LOCKED
                        """)
                .param("now", time(now))
                .query(JdbcGuildIconUploadRepository::map)
                .optional();
    }

    @Override
    public void postpone(ImageId imageId, Instant deleteAfter) {
        jdbc.sql("""
                        UPDATE guild_icon_upload
                        SET delete_after = GREATEST(:deleteAfter, COALESCE(ticket_closed_at, :deleteAfter))
                        WHERE image_id = :imageId
                        """)
                .param("deleteAfter", time(deleteAfter))
                .param("imageId", imageId.value())
                .update();
    }

    @Override
    public void delete(ImageId imageId) {
        jdbc.sql("DELETE FROM guild_icon_upload WHERE image_id = :imageId")
                .param("imageId", imageId.value())
                .update();
    }

    private Optional<GuildIconUpload> pending(GuildId guildId, ImageId imageId, String lock) {
        return jdbc.sql("SELECT " + COLUMNS + """
                         FROM guild_icon_upload
                        WHERE image_id = :imageId AND guild_id = :guildId AND expires_at IS NOT NULL
                        """ + lock)
                .param("imageId", imageId.value())
                .param("guildId", guildId.value())
                .query(JdbcGuildIconUploadRepository::map)
                .optional();
    }

    private static GuildIconUpload map(ResultSet rs, int rowNum) throws SQLException {
        return new GuildIconUpload(
                new ImageId(rs.getObject("image_id", UUID.class)),
                GuildId.of(rs.getLong("guild_id")),
                read(rs, "expires_at"),
                read(rs, "ticket_closed_at"),
                read(rs, "delete_after"));
    }

    private static OffsetDateTime time(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Instant read(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
