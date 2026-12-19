package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.event.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.Emoji;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageContent;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.Reaction;
import com.minewaku.chatter.message.message.internal.model.SendNonce;
import com.minewaku.chatter.message.message.internal.port.MessageIdGenerator;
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

/** Research R16: the payload is the client's {@code d}, keyed by channel, the kind in the {@code eventType} header. */
class KafkaMessageEventPublisherTest {

    private static final Instant CREATED = Instant.parse("2026-12-07T10:00:00Z");
    private static final GuildId GUILD = GuildId.of(123456789012345678L);
    private static final ChannelId CHANNEL = ChannelId.of(123456789012345679L);
    private static final MessageId ID = MessageId.of(123456789012345680L);
    private static final Attachment FILE =
            new Attachment(AttachmentId.of("0193a000-0000-7000-8000-000000000001"), "a.png", "image/png", 10, 4, 3);

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private final MessageIdGenerator ids = mock(MessageIdGenerator.class);
    private final ObjectMapper json = JsonMapper.builder().build();
    private KafkaMessageEventPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new KafkaMessageEventPublisher(kafka, json, ids, "message.message.v1");
        when(ids.timeOf(ID)).thenReturn(CREATED);
        when(kafka.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.<SendResult<String, String>>completedFuture(null));
    }

    @Test
    void aCreatedMessageHasTheHistoryShapeTheGuildAndTheNonce() {
        Message message = new Message(
                ID, CHANNEL, UserId.of(7), MessageContent.of("hi"), MessageId.of(5), List.of(FILE), null);

        publisher.created(GUILD, message, SendNonce.of("n1"));

        ProducerRecord<String, String> record = sent();
        assertThat(record.topic()).isEqualTo("message.message.v1");
        assertThat(record.key()).isEqualTo("123456789012345679");
        assertThat(eventType(record)).isEqualTo("MessageCreated");
        JsonNode body = json.readTree(record.value());
        assertThat(body.path("id").asString()).isEqualTo("123456789012345680");
        assertThat(body.path("guildId").asString()).isEqualTo("123456789012345678");
        assertThat(body.path("authorId").asString()).isEqualTo("7");
        assertThat(body.path("replyTo").asString()).isEqualTo("5");
        assertThat(body.path("nonce").asString()).isEqualTo("n1");
        assertThat(body.path("createdAt").asString()).isEqualTo("2026-12-07T10:00:00Z");
        assertThat(body.path("editedAt").isNull()).isTrue();
        assertThat(body.path("reactions").isArray()).isTrue();
        assertThat(body.path("reactions")).isEmpty();
        assertThat(body.path("attachments").get(0).path("id").asString()).isEqualTo(FILE.id().value().toString());
        assertThat(body.path("attachments").get(0).path("width").asInt()).isEqualTo(4);
    }

    @Test
    void anEditedMessageCarriesNoNonce() {
        Message message = new Message(ID, CHANNEL, UserId.of(7), MessageContent.of("hi"), null, List.of(), CREATED);

        publisher.edited(GUILD, message);

        ProducerRecord<String, String> record = sent();
        assertThat(eventType(record)).isEqualTo("MessageEdited");
        JsonNode body = json.readTree(record.value());
        assertThat(body.has("nonce")).isFalse();
        assertThat(body.path("editedAt").asString()).isEqualTo("2026-12-07T10:00:00Z");
        assertThat(body.has("reactions")).isFalse();
    }

    @Test
    void aDeletedMessageIsItsIds() {
        publisher.deleted(GUILD, CHANNEL, ID);

        ProducerRecord<String, String> record = sent();
        assertThat(eventType(record)).isEqualTo("MessageDeleted");
        assertThat(record.value()).isEqualTo(
                "{\"guildId\":\"123456789012345678\",\"channelId\":\"123456789012345679\",\"messageId\":\"123456789012345680\"}");
    }

    @Test
    void anAddedReactionIsItsIdsAndTheEmoji() {
        publisher.reactionAdded(GUILD, new Reaction(CHANNEL, ID, Emoji.of("👍"), UserId.of(7), CREATED));

        ProducerRecord<String, String> record = sent();
        assertThat(record.key()).isEqualTo("123456789012345679");
        assertThat(eventType(record)).isEqualTo("MessageReactionAdded");
        assertThat(record.value()).isEqualTo("{\"guildId\":\"123456789012345678\",\"channelId\":\"123456789012345679\","
                + "\"messageId\":\"123456789012345680\",\"userId\":\"7\",\"emoji\":\"👍\"}");
    }

    @Test
    void aRemovedReactionHasTheSameShape() {
        publisher.reactionRemoved(GUILD, CHANNEL, ID, Emoji.of("❤"), UserId.of(7));

        ProducerRecord<String, String> record = sent();
        assertThat(eventType(record)).isEqualTo("MessageReactionRemoved");
        JsonNode body = json.readTree(record.value());
        assertThat(body.path("userId").asString()).isEqualTo("7");
        assertThat(body.path("emoji").asString()).isEqualTo("❤️");
    }

    @Test
    void aFailedSendIsLoggedNotThrown() {
        when(kafka.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

        publisher.deleted(GUILD, CHANNEL, ID);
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
