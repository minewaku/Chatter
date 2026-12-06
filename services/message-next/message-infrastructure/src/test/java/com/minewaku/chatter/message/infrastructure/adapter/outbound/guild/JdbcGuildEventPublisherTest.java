package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.ChannelName;
import com.minewaku.chatter.message.guild.internal.model.ChannelTopic;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildDescription;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildCreated;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.MemberRemoved;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.OwnershipTransferred;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.RemovalReason;
import com.minewaku.chatter.message.guild.internal.model.GuildName;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** What the relay depends on is what lands in the change log, so the change log is what is read here. */
@SpringJUnitConfig(GuildJdbcTestSupport.Config.class)
class JdbcGuildEventPublisherTest extends GuildJdbcTestSupport {

    private static final Pattern PAYLOAD = Pattern.compile("payload\\[jsonb]:'(.*?)' occurred_at");
    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final Guild GUILD = new Guild(
            GuildId.of(123456789012345L), UserId.of(7), GuildName.of("Guild"), GuildDescription.of(""), null, T0);
    private static final Channel GENERAL = new Channel(
            ChannelId.of(123456789012346L), GUILD.id(), ChannelName.of("general"), ChannelTopic.of(""), T0);

    @Autowired
    private GuildEventPublisher events;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private ObjectMapper json;

    private ChangeLogProbe probe;

    @BeforeEach
    void startProbe() {
        probe = new ChangeLogProbe(jdbc);
    }

    @AfterEach
    void stopProbe() {
        probe.close();
    }

    @Test
    void aCommittedEventIsOneInsertAndOneDeleteAndLeavesTheTableEmpty() {
        transaction.executeWithoutResult(status -> events.publish(new GuildCreated(GUILD, List.of(GENERAL), T0)));

        List<String> changes = probe.drainOutbox();

        assertThat(changes).hasSize(2);
        assertThat(changes.get(0)).contains("INSERT:");
        assertThat(changes.get(1)).contains("DELETE:");
        assertThat(jdbc.sql("SELECT count(*) FROM outbox").query(Long.class).single()).isZero();
    }

    @Test
    void theInsertIsRoutedByGuildAndCarriesTheEvent() {
        transaction.executeWithoutResult(status -> events.publish(new GuildCreated(GUILD, List.of(GENERAL), T0)));

        String insert = probe.drainOutbox().get(0);

        assertThat(insert)
                .contains("aggregate_type[text]:'guild'")
                .contains("aggregate_id[text]:'123456789012345'")
                .contains("event_type[text]:'GuildCreated'");
        JsonNode payload = payloadOf(insert);
        assertThat(payload.get("guildId").asString()).isEqualTo("123456789012345");
        assertThat(payload.get("occurredAt").asString()).isEqualTo("2026-12-05T10:00:00Z");
        assertThat(payload.get("guild").get("ownerId").asString()).isEqualTo("7");
        assertThat(payload.get("channels").get(0).get("id").asString()).isEqualTo("123456789012346");
        assertThat(insert).contains("id[uuid]:'" + payload.get("eventId").asString() + "'");
    }

    @Test
    void aRemovalCarriesItsReason() {
        transaction.executeWithoutResult(status ->
                events.publish(new MemberRemoved(GUILD.id(), UserId.of(8), RemovalReason.BANNED, T0)));

        JsonNode payload = payloadOf(probe.drainOutbox().get(0));

        assertThat(payload.get("userId").asString()).isEqualTo("8");
        assertThat(payload.get("reason").asString()).isEqualTo("BANNED");
    }

    @Test
    void aTransferCarriesTheGuildWithItsNewOwner() {
        transaction.executeWithoutResult(status ->
                events.publish(new OwnershipTransferred(GUILD.withOwner(UserId.of(8)), UserId.of(7), T0)));

        JsonNode payload = payloadOf(probe.drainOutbox().get(0));

        assertThat(payload.get("guild").get("ownerId").asString()).isEqualTo("8");
        assertThat(payload.get("guild").get("name").asString()).isEqualTo("Guild");
        assertThat(payload.get("previousOwnerId").asString()).isEqualTo("7");
        assertThat(payload.get("newOwnerId").asString()).isEqualTo("8");
    }

    @Test
    void aRolledBackChangeIsNeverAnnounced() {
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                    events.publish(new GuildCreated(GUILD, List.of(GENERAL), T0));
                    throw new IllegalStateException("a later step failed");
                }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(probe.drainOutbox()).isEmpty();
    }

    @Test
    void publishingOutsideATransactionIsRefused() {
        assertThatThrownBy(() -> events.publish(new GuildCreated(GUILD, List.of(GENERAL), T0)))
                .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(probe.drainOutbox()).isEmpty();
    }

    private JsonNode payloadOf(String insert) {
        Matcher matcher = PAYLOAD.matcher(insert);
        assertThat(matcher.find()).isTrue();
        return json.readTree(matcher.group(1));
    }
}
