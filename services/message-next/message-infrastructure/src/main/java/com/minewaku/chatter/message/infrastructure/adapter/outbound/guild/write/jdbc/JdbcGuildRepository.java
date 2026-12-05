package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.write.jdbc;

import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildDescription;
import com.minewaku.chatter.message.guild.internal.model.GuildName;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.ImageId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JdbcGuildRepository implements GuildRepository {

    private static final String COLUMNS = "g.id, g.owner_id, g.name, g.description, g.icon_image_id, g.created_at";

    private final JdbcClient jdbc;

    JdbcGuildRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(Guild guild) {
        jdbc.sql("""
                        INSERT INTO guild (id, owner_id, name, description, icon_image_id, created_at)
                        VALUES (:id, :ownerId, :name, :description, :icon, :createdAt)
                        """)
                .param("id", guild.id().value())
                .param("ownerId", guild.ownerId().value())
                .param("name", guild.name().value())
                .param("description", guild.description().value())
                .param("icon", guild.icon() == null ? null : guild.icon().value())
                .param("createdAt", JdbcTime.of(guild.createdAt()))
                .update();
    }

    @Override
    public Optional<Guild> find(GuildId id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM guild g WHERE g.id = :id")
                .param("id", id.value())
                .query(JdbcGuildRepository::map)
                .optional();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Guild> lock(GuildId id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM guild g WHERE g.id = :id FOR UPDATE")
                .param("id", id.value())
                .query(JdbcGuildRepository::map)
                .optional();
    }

    @Override
    public void update(Guild guild) {
        jdbc.sql("""
                        UPDATE guild SET owner_id = :ownerId, name = :name, description = :description,
                            icon_image_id = :icon
                        WHERE id = :id
                        """)
                .param("id", guild.id().value())
                .param("ownerId", guild.ownerId().value())
                .param("name", guild.name().value())
                .param("description", guild.description().value())
                .param("icon", guild.icon() == null ? null : guild.icon().value())
                .update();
    }

    @Override
    public void delete(GuildId id) {
        jdbc.sql("DELETE FROM guild WHERE id = :id").param("id", id.value()).update();
    }

    @Override
    public List<Guild> listForMember(UserId userId) {
        return jdbc.sql("SELECT " + COLUMNS + """
                         FROM guild g JOIN member m ON m.guild_id = g.id
                        WHERE m.user_id = :userId
                        ORDER BY g.id
                        """)
                .param("userId", userId.value())
                .query(JdbcGuildRepository::map)
                .list();
    }

    private static Guild map(ResultSet rs, int rowNum) throws SQLException {
        UUID icon = rs.getObject("icon_image_id", UUID.class);
        return new Guild(
                GuildId.of(rs.getLong("id")),
                UserId.of(rs.getLong("owner_id")),
                GuildName.of(rs.getString("name")),
                GuildDescription.of(rs.getString("description")),
                icon == null ? null : new ImageId(icon),
                JdbcTime.read(rs, "created_at"));
    }
}
