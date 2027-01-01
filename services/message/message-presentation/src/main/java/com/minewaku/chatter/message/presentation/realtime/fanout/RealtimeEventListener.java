package com.minewaku.chatter.message.presentation.realtime.fanout;

import java.nio.charset.StandardCharsets;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Reads every event of the message and guild topics on every instance, since the sockets an event is for may be on any
 * of them. Each start of an instance is therefore a consumer group of its own, which begins at the end of the topics:
 * events from while the instance was down are not replayed, clients recover messages with {@code after}, and a
 * reconnect reads membership afresh. After a Kafka outage the group goes on from where it was.
 *
 * <p>One thread, as {@link RealtimeDispatcher} expects. Guild events also go to {@link AccessCacheInvalidator}, before
 * they are dispatched. An event that fails is logged and skipped, never retried: it would hold up the ones behind it.
 */
@Component
public class RealtimeEventListener {

    static final String LISTENER_ID = "realtime-events";

    private static final Logger log = LoggerFactory.getLogger(RealtimeEventListener.class);

    private final RealtimeDispatcher dispatcher;
    private final AccessCacheInvalidator accessCache;
    private final String guildTopic;

    RealtimeEventListener(
            RealtimeDispatcher dispatcher,
            AccessCacheInvalidator accessCache,
            @Value("${message.messaging.guild-topic}") String guildTopic) {
        this.dispatcher = dispatcher;
        this.accessCache = accessCache;
        this.guildTopic = guildTopic;
    }

    // topics are created by the infrastructure with their partition count, never by subscribing to them; the metadata
    // age is how soon a topic or partition created later is found
    @KafkaListener(
            id = LISTENER_ID,
            groupId = "message-realtime-#{T(java.util.UUID).randomUUID()}",
            topics = {"${message.messaging.messages-topic}", "${message.messaging.guild-topic}"},
            concurrency = "1",
            properties = {
                "auto.offset.reset=latest",
                "allow.auto.create.topics=false",
                "metadata.max.age.ms=60000"
            })
    void onEvent(ConsumerRecord<String, String> record) {
        Header header = record.headers().lastHeader("eventType");
        String eventType = header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
        try {
            if (record.topic().equals(guildTopic)) {
                accessCache.onGuildEvent(eventType, record.value());
                dispatcher.onGuildEvent(eventType, record.value());
            } else {
                dispatcher.onMessageEvent(eventType, record.value());
            }
        } catch (RuntimeException e) {
            log.warn("realtime event not dispatched topic={} eventType={}", record.topic(), eventType, e);
        }
    }
}
