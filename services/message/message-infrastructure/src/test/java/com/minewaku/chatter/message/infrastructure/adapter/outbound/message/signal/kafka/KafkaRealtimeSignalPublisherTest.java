package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.signal.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.message.internal.model.PresenceStatus;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Typing keyed by channel, presence keyed by user, both on the messages topic with the kind in a header. */
class KafkaRealtimeSignalPublisherTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private final ObjectMapper json = JsonMapper.builder().build();
    private KafkaRealtimeSignalPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new KafkaRealtimeSignalPublisher(kafka, json, "message.message.v1");
        when(kafka.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.<SendResult<String, String>>completedFuture(null));
    }

    @Test
    void typingIsTheClientsShapeKeyedByChannel() {
        publisher.typingStarted(
                GuildId.of(123456789012345678L),
                ChannelId.of(123456789012345679L),
                UserId.of(7),
                Instant.parse("2026-12-07T10:00:00Z"));

        ProducerRecord<String, String> record = sent();
        assertThat(record.topic()).isEqualTo("message.message.v1");
        assertThat(record.key()).isEqualTo("123456789012345679");
        assertThat(eventType(record)).isEqualTo("TypingStarted");
        assertThat(record.value())
                .isEqualTo("{\"guildId\":\"123456789012345678\",\"channelId\":\"123456789012345679\","
                        + "\"userId\":\"7\",\"timestamp\":\"2026-12-07T10:00:00Z\"}");
    }

    @Test
    void presenceCarriesTheGuildsKeyedByUser() {
        publisher.presenceChanged(UserId.of(7), PresenceStatus.OFFLINE, List.of(GuildId.of(100), GuildId.of(101)));

        ProducerRecord<String, String> record = sent();
        assertThat(record.key()).isEqualTo("7");
        assertThat(eventType(record)).isEqualTo("PresenceUpdated");
        JsonNode body = json.readTree(record.value());
        assertThat(body.path("userId").asString()).isEqualTo("7");
        assertThat(body.path("status").asString()).isEqualTo("offline");
        assertThat(body.path("guildIds").get(1).asString()).isEqualTo("101");
    }

    @Test
    void aFailedSendIsOnlyLogged() {
        when(kafka.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.<SendResult<String, String>>failedFuture(new IllegalStateException("down")));

        publisher.presenceChanged(UserId.of(7), PresenceStatus.ONLINE, List.of(GuildId.of(100)));
    }

    @SuppressWarnings("unchecked")
    private ProducerRecord<String, String> sent() {
        ArgumentCaptor<ProducerRecord<String, String>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafka).send(captor.capture());
        return captor.getValue();
    }

    private static String eventType(ProducerRecord<String, String> record) {
        return new String(record.headers().lastHeader("eventType").value(), StandardCharsets.UTF_8);
    }
}
