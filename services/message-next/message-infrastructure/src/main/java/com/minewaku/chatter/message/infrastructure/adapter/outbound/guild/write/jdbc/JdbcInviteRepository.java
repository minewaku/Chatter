package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.write.jdbc;

import com.minewaku.chatter.message.guild.internal.model.Invite;
import com.minewaku.chatter.message.guild.internal.model.InviteCode;
import com.minewaku.chatter.message.guild.internal.port.InviteRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class JdbcInviteRepository implements InviteRepository {

    private static final String COLUMNS = "code, guild_id, inviter_id, max_uses, uses, expires_at, created_at";

    private final JdbcClient jdbc;

    JdbcInviteRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insert(Invite invite) {
        return jdbc.sql("""
                        INSERT INTO invite (code, guild_id, inviter_id, max_uses, uses, expires_at, created_at)
                        VALUES (:code, :guildId, :inviterId, :maxUses, :uses, :expiresAt, :createdAt)
                        ON CONFLICT (code) DO NOTHING
                        """)
                .param("code", invite.code().value())
                .param("guildId", invite.guildId().value())
                .param("inviterId", invite.inviterId().value())
                .param("maxUses", invite.maxUses())
                .param("uses", invite.uses())
                .param("expiresAt", JdbcTime.of(invite.expiresAt()))
                .param("createdAt", JdbcTime.of(invite.createdAt()))
                .update() == 1;
    }

    @Override
    public Optional<Invite> find(InviteCode code) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM invite WHERE code = :code")
                .param("code", code.value())
                .query(JdbcInviteRepository::map)
                .optional();
    }

    @Override
    public List<Invite> listInvites(GuildId guildId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM invite WHERE guild_id = :guildId ORDER BY created_at DESC, code")
                .param("guildId", guildId.value())
                .query(JdbcInviteRepository::map)
                .list();
    }

    @Override
    public boolean delete(InviteCode code) {
        return jdbc.sql("DELETE FROM invite WHERE code = :code").param("code", code.value()).update() == 1;
    }

    @Override
    public boolean use(InviteCode code, Instant now) {
        return jdbc.sql("""
                        UPDATE invite SET uses = uses + 1
                        WHERE code = :code
                          AND (max_uses IS NULL OR uses < max_uses)
                          AND (expires_at IS NULL OR expires_at > :now)
                        """)
                .param("code", code.value())
                .param("now", JdbcTime.of(now))
                .update() == 1;
    }

    private static Invite map(ResultSet rs, int rowNum) throws SQLException {
        return new Invite(
                InviteCode.of(rs.getString("code")),
                GuildId.of(rs.getLong("guild_id")),
                UserId.of(rs.getLong("inviter_id")),
                rs.getObject("max_uses", Integer.class),
                rs.getInt("uses"),
                JdbcTime.read(rs, "expires_at"),
                JdbcTime.read(rs, "created_at"));
    }
}
