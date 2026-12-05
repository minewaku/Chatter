package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.write.jdbc;

import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.ChannelName;
import com.minewaku.chatter.message.guild.internal.model.ChannelTopic;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class JdbcChannelRepository implements ChannelRepository {

    private static final String COLUMNS = "id, guild_id, name, topic, created_at";

    private final JdbcClient jdbc;

    JdbcChannelRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(Channel channel) {
        jdbc.sql("""
                        INSERT INTO channel (id, guild_id, name, topic, created_at)
                        VALUES (:id, :guildId, :name, :topic, :createdAt)
                        """)
                .param("id", channel.id().value())
                .param("guildId", channel.guildId().value())
                .param("name", channel.name().value())
                .param("topic", channel.topic().value())
                .param("createdAt", JdbcTime.of(channel.createdAt()))
                .update();
    }

    @Override
    public Optional<Channel> find(ChannelId id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM channel WHERE id = :id")
                .param("id", id.value())
                .query(JdbcChannelRepository::map)
                .optional();
    }

    @Override
    public void update(Channel channel) {
        jdbc.sql("UPDATE channel SET name = :name, topic = :topic WHERE id = :id")
                .param("id", channel.id().value())
                .param("name", channel.name().value())
                .param("topic", channel.topic().value())
                .update();
    }

    @Override
    public void delete(ChannelId id) {
        jdbc.sql("DELETE FROM channel WHERE id = :id").param("id", id.value()).update();
    }

    @Override
    public List<Channel> listByGuild(GuildId guildId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM channel WHERE guild_id = :guildId ORDER BY id")
                .param("guildId", guildId.value())
                .query(JdbcChannelRepository::map)
                .list();
    }

    @Override
    public List<Channel> listByGuilds(Collection<GuildId> guildIds) {
        if (guildIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT " + COLUMNS + " FROM channel WHERE guild_id IN (:guildIds) ORDER BY guild_id, id")
                .param("guildIds", guildIds.stream().map(GuildId::value).toList())
                .query(JdbcChannelRepository::map)
                .list();
    }

    private static Channel map(ResultSet rs, int rowNum) throws SQLException {
        return new Channel(
                ChannelId.of(rs.getLong("id")),
                GuildId.of(rs.getLong("guild_id")),
                ChannelName.of(rs.getString("name")),
                ChannelTopic.of(rs.getString("topic")),
                JdbcTime.read(rs, "created_at"));
    }
}
