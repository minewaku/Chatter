package com.minewaku.chatter.message.presentation.realtime.fanout;

import com.minewaku.chatter.message.presentation.realtime.RealtimeProperties;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.PartitionInfo;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.WakeupException;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.stereotype.Component;

/**
 * Reads every event of the message and guild topics on every instance (research R16, "Between instances"). It joins no
 * consumer group: it assigns itself all partitions and starts at their end, so it never shares partitions with another
 * instance and commits nothing. Events missed while an instance is down are not replayed; clients recover messages
 * with {@code after}, and a reconnect reads membership afresh.
 *
 * <p>Every {@code topicCheckInterval} it looks for partitions that appeared since, a topic created after start-up
 * included, and reads those from their beginning, so their first events are not skipped.
 *
 * <p>Guild events also go to {@link AccessChanges}, before they are dispatched. The membership cache is told the feed
 * started once the guild topic's positions are fixed, and that it stopped whenever the consumer goes away, so it only
 * remembers access while every change is being read (research R19).
 */
@Component
public class EventFeed implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(EventFeed.class);
    private static final Duration POLL = Duration.ofMillis(500);
    private static final Duration ERROR_PAUSE = Duration.ofSeconds(1);

    private final ConsumerFactory<?, ?> consumers;
    private final RealtimeDispatcher dispatcher;
    private final AccessChanges accessChanges;
    private final RealtimeProperties properties;
    private final String messagesTopic;
    private final String guildTopic;

    private volatile boolean running;
    private volatile Thread thread;
    private volatile Consumer<String, String> consumer;
    private volatile boolean assigned;
    private volatile int partitions;

    EventFeed(
            ConsumerFactory<?, ?> consumers,
            RealtimeDispatcher dispatcher,
            AccessChanges accessChanges,
            RealtimeProperties properties,
            @Value("${message.messaging.messages-topic}") String messagesTopic,
            @Value("${message.messaging.guild-topic}") String guildTopic) {
        this.consumers = consumers;
        this.dispatcher = dispatcher;
        this.accessChanges = accessChanges;
        this.properties = properties;
        this.messagesTopic = messagesTopic;
        this.guildTopic = guildTopic;
    }

    @Override
    public void start() {
        running = true;
        thread = Thread.ofPlatform().name("realtime-feed").daemon(true).start(this::run);
    }

    @Override
    public void stop() {
        running = false;
        Consumer<String, String> polling = consumer;
        if (polling != null) {
            polling.wakeup();
        }
        Thread feeding = thread;
        if (feeding != null) {
            try {
                feeding.join(Duration.ofSeconds(5));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        thread = null;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** True once the feed holds partitions of both topics. */
    public boolean isAssigned() {
        return assigned;
    }

    /** How many partitions the feed reads. */
    int partitions() {
        return partitions;
    }

    private void run() {
        while (running) {
            try (Consumer<String, String> created = createConsumer()) {
                consumer = created;
                feed(created);
            } catch (WakeupException e) {
                // stopping
            } catch (RuntimeException e) {
                log.warn("realtime feed failed, starting over", e);
                pause();
            } finally {
                consumer = null;
                accessChanges.feedStopped();
            }
        }
    }

    private void feed(Consumer<String, String> consumer) {
        Set<TopicPartition> held = new HashSet<>();
        long nextCheck = 0;
        while (running) {
            if (System.nanoTime() - nextCheck >= 0) {
                assign(consumer, held);
                nextCheck = System.nanoTime() + properties.topicCheckInterval().toNanos();
            }
            if (held.isEmpty()) {
                pause();
                continue;
            }
            for (ConsumerRecord<String, String> record : consumer.poll(POLL)) {
                handle(record);
            }
        }
    }

    /** Adds the partitions not held yet: at the end on the first pass, from the beginning afterwards. */
    private void assign(Consumer<String, String> consumer, Set<TopicPartition> held) {
        Map<String, List<PartitionInfo>> topics = consumer.listTopics(Duration.ofSeconds(10));
        Set<TopicPartition> all = topics.entrySet().stream()
                .filter(entry -> entry.getKey().equals(messagesTopic) || entry.getKey().equals(guildTopic))
                .flatMap(entry -> entry.getValue().stream())
                .map(info -> new TopicPartition(info.topic(), info.partition()))
                .collect(Collectors.toSet());
        Set<TopicPartition> added = new HashSet<>(all);
        added.removeAll(held);
        if (added.isEmpty()) {
            return;
        }
        boolean first = held.isEmpty();
        boolean guildHeld = held.stream().anyMatch(p -> p.topic().equals(guildTopic));
        consumer.assign(all); // positions of partitions already held are kept
        if (first) {
            consumer.seekToEnd(added);
        } else {
            consumer.seekToBeginning(added);
        }
        added.forEach(consumer::position); // a seek is lazy: fix the position now, before the cache trusts the feed
        held.addAll(added);
        if (!guildHeld && held.stream().anyMatch(p -> p.topic().equals(guildTopic))) {
            accessChanges.feedStarted();
        }
        boolean both = held.stream().anyMatch(p -> p.topic().equals(messagesTopic))
                && held.stream().anyMatch(p -> p.topic().equals(guildTopic));
        if (!both) {
            log.warn("realtime feed is missing a topic; looking again in {}", properties.topicCheckInterval());
        }
        this.assigned = both;
        this.partitions = held.size();
        log.info("realtime feed assigned partitions={}", held.size());
    }

    private void handle(ConsumerRecord<String, String> record) {
        Header header = record.headers().lastHeader("eventType");
        String eventType = header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
        if (record.topic().equals(guildTopic)) {
            accessChanges.onGuildEvent(eventType, record.value()); // in memory only; a failure ends the feed
        }
        try {
            if (record.topic().equals(messagesTopic)) {
                dispatcher.onMessageEvent(eventType, record.value());
            } else {
                dispatcher.onGuildEvent(eventType, record.value());
            }
        } catch (RuntimeException e) {
            log.warn("realtime event not dispatched topic={} eventType={}", record.topic(), eventType, e);
        }
    }

    @SuppressWarnings("unchecked")
    private Consumer<String, String> createConsumer() {
        Properties overrides = new Properties();
        overrides.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        overrides.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "latest");
        overrides.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        overrides.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        return (Consumer<String, String>) consumers.createConsumer(null, "realtime-feed", null, overrides);
    }

    private void pause() {
        try {
            Thread.sleep(ERROR_PAUSE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            running = false;
        }
    }
}
