package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.event.kafka;

import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.port.MessageEvents;
import com.minewaku.chatter.message.shared.model.ChannelId;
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
 */
@Component
public class KafkaMessageEvents implements MessageEvents {

    private static final Logger log = LoggerFactory.getLogger(KafkaMessageEvents.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final String topic;

    KafkaMessageEvents(
            KafkaTemplate<String, String> kafka,
            ObjectMapper json,
            @Value("${message.messaging.messages-topic}") String topic) {
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
    }

    @Override
    public void created(Message message) {
        send("MessageCreated", message.channelId(), body(message));
    }

    @Override
    public void edited(Message message) {
        send("MessageEdited", message.channelId(), body(message));
    }

    @Override
    public void deleted(ChannelId channelId, MessageId messageId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("channelId", Long.toString(channelId.value()));
        body.put("messageId", Long.toString(messageId.value()));
        send("MessageDeleted", channelId, body);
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

    /** Ids are strings: they do not fit in a JavaScript number. */
    private static Map<String, Object> body(Message message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("channelId", Long.toString(message.channelId().value()));
        body.put("messageId", Long.toString(message.id().value()));
        body.put("authorId", Long.toString(message.authorId().value()));
        body.put("content", message.content().value());
        body.put("replyTo", message.replyTo() == null ? null : Long.toString(message.replyTo().value()));
        body.put("attachments", attachments(message.attachments()));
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
