package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.signal.kafka;

import com.minewaku.chatter.message.message.internal.model.PresenceStatus;
import com.minewaku.chatter.message.message.internal.port.RealtimeSignalPublisher;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Sends typing and presence on {@code message.messages-topic}, the topic every instance already reads for the realtime
 * fan-out, with the kind in the {@code eventType} header: {@code TypingStarted} keyed by channel id, as the messages of
 * that channel, and {@code PresenceUpdated} keyed by user id, so one user's changes stay in order. Asynchronous and
 * best effort, as the message events.
 *
 * <p>{@code TypingStarted} is the client's {@code d} as is: {@code guildId}, {@code channelId}, {@code userId},
 * {@code timestamp}. {@code PresenceUpdated} carries {@code userId}, {@code status} and the user's {@code guildIds};
 * the fan-out uses the guilds to find the sessions and does not pass them on.
 */
@Component
public class KafkaRealtimeSignalPublisher implements RealtimeSignalPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaRealtimeSignalPublisher.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final String topic;

    KafkaRealtimeSignalPublisher(
            KafkaTemplate<String, String> kafka,
            ObjectMapper json,
            @Value("${message.messaging.messages-topic}") String topic) {
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
    }

    @Override
    public void typingStarted(GuildId guildId, ChannelId channelId, UserId userId, Instant at) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("guildId", Long.toString(guildId.value()));
        body.put("channelId", Long.toString(channelId.value()));
        body.put("userId", Long.toString(userId.value()));
        body.put("timestamp", at.toString());
        send("TypingStarted", Long.toString(channelId.value()), body);
    }

    @Override
    public void presenceChanged(UserId userId, PresenceStatus status, Collection<GuildId> guildIds) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", Long.toString(userId.value()));
        body.put("status", status.name().toLowerCase(Locale.ROOT));
        body.put("guildIds", guildIds.stream().map(id -> Long.toString(id.value())).toList());
        send("PresenceUpdated", Long.toString(userId.value()), body);
    }

    private void send(String eventType, String key, Map<String, Object> body) {
        ProducerRecord<String, String> record = new ProducerRecord<>(topic, key, json.writeValueAsString(body));
        record.headers().add("eventType", eventType.getBytes(StandardCharsets.UTF_8));
        kafka.send(record).whenComplete((result, failure) -> {
            if (failure != null) {
                log.warn("realtime signal not sent eventType={} key={}", eventType, key, failure);
            }
        });
    }
}
