package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.write.jdbc;

import com.minewaku.chatter.message.guild.internal.model.Member;
import com.minewaku.chatter.message.guild.internal.port.MemberRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class JdbcMemberRepository implements MemberRepository {

    private final JdbcClient jdbc;

    JdbcMemberRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insert(Member member) {
        return jdbc.sql("""
                        INSERT INTO member (guild_id, user_id, joined_at) VALUES (:guildId, :userId, :joinedAt)
                        ON CONFLICT (guild_id, user_id) DO NOTHING
                        """)
                .param("guildId", member.guildId().value())
                .param("userId", member.userId().value())
                .param("joinedAt", JdbcTime.of(member.joinedAt()))
                .update() == 1;
    }

    @Override
    public Optional<Member> find(GuildId guildId, UserId userId) {
        return jdbc.sql("SELECT guild_id, user_id, joined_at FROM member WHERE guild_id = :guildId AND user_id = :userId")
                .param("guildId", guildId.value())
                .param("userId", userId.value())
                .query(JdbcMemberRepository::map)
                .optional();
    }

    @Override
    public boolean delete(GuildId guildId, UserId userId) {
        return jdbc.sql("DELETE FROM member WHERE guild_id = :guildId AND user_id = :userId")
                        .param("guildId", guildId.value())
                        .param("userId", userId.value())
                        .update() == 1;
    }

    @Override
    public List<Member> page(GuildId guildId, UserId after, int limit) {
        return jdbc.sql("""
                        SELECT guild_id, user_id, joined_at FROM member
                        WHERE guild_id = :guildId AND user_id > :after
                        ORDER BY user_id LIMIT :limit
                        """)
                .param("guildId", guildId.value())
                .param("after", after == null ? 0L : after.value())
                .param("limit", limit)
                .query(JdbcMemberRepository::map)
                .list();
    }

    private static Member map(ResultSet rs, int rowNum) throws SQLException {
        return new Member(
                GuildId.of(rs.getLong("guild_id")),
                UserId.of(rs.getLong("user_id")),
                JdbcTime.read(rs, "joined_at"));
    }
}
