package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.write.jdbc;

import com.minewaku.chatter.message.guild.internal.model.Ban;
import com.minewaku.chatter.message.guild.internal.model.BanReason;
import com.minewaku.chatter.message.guild.internal.port.BanRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class JdbcBanRepository implements BanRepository {

    private final JdbcClient jdbc;

    JdbcBanRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(Ban ban) {
        jdbc.sql("""
                        INSERT INTO ban (guild_id, user_id, banned_by, reason, banned_at)
                        VALUES (:guildId, :userId, :bannedBy, :reason, :bannedAt)
                        ON CONFLICT (guild_id, user_id) DO UPDATE
                            SET banned_by = EXCLUDED.banned_by, reason = EXCLUDED.reason, banned_at = EXCLUDED.banned_at
                        """)
                .param("guildId", ban.guildId().value())
                .param("userId", ban.userId().value())
                .param("bannedBy", ban.bannedBy().value())
                .param("reason", ban.reason() == null ? null : ban.reason().value())
                .param("bannedAt", JdbcTime.of(ban.bannedAt()))
                .update();
    }

    @Override
    public boolean isBanned(GuildId guildId, UserId userId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM ban WHERE guild_id = :guildId AND user_id = :userId)")
                .param("guildId", guildId.value())
                .param("userId", userId.value())
                .query(Boolean.class)
                .single();
    }

    @Override
    public boolean deleteBan(GuildId guildId, UserId userId) {
        return jdbc.sql("DELETE FROM ban WHERE guild_id = :guildId AND user_id = :userId")
                        .param("guildId", guildId.value())
                        .param("userId", userId.value())
                        .update() == 1;
    }

    @Override
    public List<Ban> listBans(GuildId guildId) {
        return jdbc.sql("""
                        SELECT guild_id, user_id, banned_by, reason, banned_at FROM ban
                        WHERE guild_id = :guildId ORDER BY banned_at DESC, user_id
                        """)
                .param("guildId", guildId.value())
                .query(JdbcBanRepository::map)
                .list();
    }

    private static Ban map(ResultSet rs, int rowNum) throws SQLException {
        return new Ban(
                GuildId.of(rs.getLong("guild_id")),
                UserId.of(rs.getLong("user_id")),
                UserId.of(rs.getLong("banned_by")),
                BanReason.ofNullable(rs.getString("reason")),
                JdbcTime.read(rs, "banned_at"));
    }
}
