package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.event.jdbc;

import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.ChannelCreated;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.ChannelDeleted;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.ChannelUpdated;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildCreated;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildDeleted;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildUpdated;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.MemberAdded;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.MemberRemoved;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.OwnershipTransferred;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.shared.port.UniqueStringIdGenerator;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Writes each guild event as an outbox row and removes it again in the same transaction, as identity-access does: the
 * table stays empty at rest and the change-capture relay reads the insert from the change log. {@code aggregate_type}
 * {@code guild} routes it to {@code message.guild.v1}; {@code aggregate_id}, the guild id, is the record key, so one
 * guild's events stay in order. Every payload carries {@code eventId}, {@code guildId} and {@code occurredAt}; ids are
 * strings, since they do not fit in a JavaScript number.
 */
@Component
public class JdbcGuildEventPublisher implements GuildEventPublisher {

    private static final String AGGREGATE_TYPE = "guild";

    private final JdbcClient jdbc;
    private final UniqueStringIdGenerator ids;
    private final ObjectMapper json;

    JdbcGuildEventPublisher(JdbcClient jdbc, UniqueStringIdGenerator ids, ObjectMapper json) {
        this.jdbc = jdbc;
        this.ids = ids;
        this.json = json;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(GuildEvent event) {
        UUID id = UUID.fromString(ids.nextId());
        String guildId = Long.toString(event.guildId().value());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", id.toString());
        payload.put("guildId", guildId);
        payload.put("occurredAt", event.occurredAt().toString());
        payload.putAll(body(event));

        jdbc.sql("""
                        INSERT INTO outbox (id, aggregate_type, aggregate_id, event_type, payload, occurred_at)
                        VALUES (:id, :aggregateType, :aggregateId, :eventType, CAST(:payload AS jsonb), :occurredAt)
                        """)
                .param("id", id)
                .param("aggregateType", AGGREGATE_TYPE)
                .param("aggregateId", guildId)
                .param("eventType", eventType(event))
                .param("payload", json.writeValueAsString(payload))
                .param("occurredAt", event.occurredAt().atOffset(ZoneOffset.UTC))
                .update();
        jdbc.sql("DELETE FROM outbox WHERE id = :id").param("id", id).update();
    }

    /** The name on the wire, in the {@code eventType} header. Consumers match on it, so it does not follow the class name. */
    private static String eventType(GuildEvent event) {
        return switch (event) {
            case GuildCreated ignored -> "GuildCreated";
            case GuildUpdated ignored -> "GuildUpdated";
            case GuildDeleted ignored -> "GuildDeleted";
            case ChannelCreated ignored -> "ChannelCreated";
            case ChannelUpdated ignored -> "ChannelUpdated";
            case ChannelDeleted ignored -> "ChannelDeleted";
            case MemberAdded ignored -> "MemberAdded";
            case MemberRemoved ignored -> "MemberRemoved";
            case OwnershipTransferred ignored -> "OwnershipTransferred";
        };
    }

    private static Map<String, Object> body(GuildEvent event) {
        Map<String, Object> body = new LinkedHashMap<>();
        switch (event) {
            case GuildCreated created -> {
                body.put("guild", guild(created.guild()));
                body.put("channels", created.channels().stream().map(JdbcGuildEventPublisher::channel).toList());
            }
            case GuildUpdated updated -> body.put("guild", guild(updated.guild()));
            case GuildDeleted ignored -> {}
            case ChannelCreated created -> body.put("channel", channel(created.channel()));
            case ChannelUpdated updated -> body.put("channel", channel(updated.channel()));
            case ChannelDeleted deleted -> body.put("channelId", Long.toString(deleted.channelId().value()));
            case MemberAdded added -> {
                body.put("userId", Long.toString(added.member().userId().value()));
                body.put("joinedAt", added.member().joinedAt().toString());
            }
            case MemberRemoved removed -> {
                body.put("userId", Long.toString(removed.userId().value()));
                body.put("reason", removed.reason().name());
            }
            case OwnershipTransferred transferred -> {
                body.put("guild", guild(transferred.guild()));
                body.put("previousOwnerId", Long.toString(transferred.previousOwnerId().value()));
                body.put("newOwnerId", Long.toString(transferred.newOwnerId().value()));
            }
        }
        return body;
    }

    private static Map<String, Object> guild(Guild guild) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", Long.toString(guild.id().value()));
        body.put("ownerId", Long.toString(guild.ownerId().value()));
        body.put("name", guild.name().value());
        body.put("description", guild.description().value());
        body.put("iconId", guild.icon() == null ? null : guild.icon().value().toString());
        body.put("createdAt", guild.createdAt().toString());
        return body;
    }

    private static Map<String, Object> channel(Channel channel) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", Long.toString(channel.id().value()));
        body.put("guildId", Long.toString(channel.guildId().value()));
        body.put("name", channel.name().value());
        body.put("topic", channel.topic().value());
        body.put("createdAt", channel.createdAt().toString());
        return body;
    }
}
