package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.event.kafka;

import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.Emoji;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.Reaction;
import com.minewaku.chatter.message.message.internal.model.SendNonce;
import com.minewaku.chatter.message.message.internal.port.MessageEventPublisher;
import com.minewaku.chatter.message.message.internal.port.MessageIdGenerator;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Announces messages on {@code message.messages-topic}, keyed by channel id so one channel's events stay in order. The
 * kind of event is in the {@code eventType} header, as on the identity-access topics. Sending is asynchronous and best
 * effort: a failure is logged and never fails the request, because the message store is the commit point.
 *
 * <p>The payload is what the realtime fan-out sends to clients as is (research R16): a created or edited message has
 * the shape history returns, plus {@code guildId}, and {@code nonce} when created. An edited one has no
 * {@code reactions}: the edit did not change them, and {@code me} differs per reader. A deleted one is {@code guildId},
 * {@code channelId} and {@code messageId}. Ids are strings: they do not fit in a JavaScript number.
 */
@Component
public class KafkaMessageEventPublisher implements MessageEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaMessageEventPublisher.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final MessageIdGenerator ids;
    private final String topic;

    KafkaMessageEventPublisher(
            KafkaTemplate<String, String> kafka,
            ObjectMapper json,
            MessageIdGenerator ids,
            @Value("${message.messaging.messages-topic}") String topic) {
        this.kafka = kafka;
        this.json = json;
        this.ids = ids;
        this.topic = topic;
    }

    @Override
    public void created(GuildId guildId, Message message, SendNonce nonce) {
        Map<String, Object> body = body(guildId, message);
        body.put("reactions", List.of()); // nobody can have reacted yet
        body.put("nonce", nonce == null ? null : nonce.value());
        send("MessageCreated", message.channelId(), body);
    }

    @Override
    public void edited(GuildId guildId, Message message) {
        send("MessageEdited", message.channelId(), body(guildId, message));
    }

    @Override
    public void deleted(GuildId guildId, ChannelId channelId, MessageId messageId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("guildId", Long.toString(guildId.value()));
        body.put("channelId", Long.toString(channelId.value()));
        body.put("messageId", Long.toString(messageId.value()));
        send("MessageDeleted", channelId, body);
    }

    @Override
    public void reactionAdded(GuildId guildId, Reaction reaction) {
        send("MessageReactionAdded", reaction.channelId(), reactionBody(
                guildId, reaction.channelId(), reaction.messageId(), reaction.emoji(), reaction.userId()));
    }

    @Override
    public void reactionRemoved(GuildId guildId, ChannelId channelId, MessageId messageId, Emoji emoji, UserId userId) {
        send("MessageReactionRemoved", channelId, reactionBody(guildId, channelId, messageId, emoji, userId));
    }

    private static Map<String, Object> reactionBody(
            GuildId guildId, ChannelId channelId, MessageId messageId, Emoji emoji, UserId userId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("guildId", Long.toString(guildId.value()));
        body.put("channelId", Long.toString(channelId.value()));
        body.put("messageId", Long.toString(messageId.value()));
        body.put("userId", Long.toString(userId.value()));
        body.put("emoji", emoji.value());
        return body;
    }

    private void send(String eventType, ChannelId channelId, Map<String, Object> body) {
        ProducerRecord<String, String> record =
                new ProducerRecord<>(topic, Long.toString(channelId.value()), json.writeValueAsString(body));
        record.headers().add("eventType", eventType.getBytes(StandardCharsets.UTF_8));
        kafka.send(record).whenComplete((result, failure) -> {
            if (failure != null) {
                log.warn("message event not sent eventType={} channelId={}", eventType, channelId.value(), failure);
            }
        });
    }

    private Map<String, Object> body(GuildId guildId, Message message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", Long.toString(message.id().value()));
        body.put("guildId", Long.toString(guildId.value()));
        body.put("channelId", Long.toString(message.channelId().value()));
        body.put("authorId", Long.toString(message.authorId().value()));
        body.put("content", message.content().value());
        body.put("replyTo", message.replyTo() == null ? null : Long.toString(message.replyTo().value()));
        body.put("attachments", attachments(message.attachments()));
        body.put("createdAt", ids.timeOf(message.id()).toString());
        body.put("editedAt", message.editedAt() == null ? null : message.editedAt().toString());
        return body;
    }

    private static List<Map<String, Object>> attachments(List<Attachment> attachments) {
        return attachments.stream()
                .map(attachment -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", attachment.id().value().toString());
                    item.put("fileName", attachment.fileName());
                    item.put("contentType", attachment.contentType());
                    item.put("size", attachment.size());
                    item.put("width", attachment.width());
                    item.put("height", attachment.height());
                    return item;
                })
                .toList();
    }
}
