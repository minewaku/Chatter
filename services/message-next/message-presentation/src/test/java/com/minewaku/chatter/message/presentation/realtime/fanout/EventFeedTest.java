package com.minewaku.chatter.message.presentation.realtime.fanout;

import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.minewaku.chatter.message.presentation.realtime.RealtimeProperties;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.testcontainers.kafka.ConfluentKafkaContainer;

/** The feed reads every partition without a consumer group, from the end, and finds topics created later. */
class EventFeedTest {

    private static final ConfluentKafkaContainer KAFKA = new ConfluentKafkaContainer("confluentinc/cp-kafka:7.6.0");

    private static Admin admin;
    private static KafkaProducer<String, String> producer;

    private final RealtimeDispatcher dispatcher = mock(RealtimeDispatcher.class);
    private final AccessChanges accessChanges = mock(AccessChanges.class);
    private final String messages = "messages-" + UUID.randomUUID();
    private final String guilds = "guilds-" + UUID.randomUUID();
    private EventFeed feed;

    @BeforeAll
    static void startKafka() {
        KAFKA.start();
        admin = Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers()));
        producer = new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class));
    }

    @AfterAll
    static void stopKafka() {
        producer.close();
        admin.close();
        KAFKA.stop();
    }

    @AfterEach
    void stopFeed() {
        if (feed != null) {
            feed.stop();
        }
    }

    @Test
    void readsNewEventsOfBothTopicsAndNotOldOnes() throws Exception {
        createTopic(messages, 3);
        createTopic(guilds, 3);
        send(messages, "MessageCreated", "{\"old\":true}");

        start();
        await().atMost(Duration.ofSeconds(30)).until(feed::isAssigned);
        send(messages, "MessageCreated", "{\"id\":\"1\"}");
        send(guilds, "MemberRemoved", "{\"guildId\":\"101\"}");

        verify(dispatcher, timeout(10_000)).onMessageEvent("MessageCreated", "{\"id\":\"1\"}");
        verify(dispatcher, timeout(10_000)).onGuildEvent("MemberRemoved", "{\"guildId\":\"101\"}");
        verify(dispatcher, never()).onMessageEvent("MessageCreated", "{\"old\":true}");
        verify(accessChanges).onGuildEvent("MemberRemoved", "{\"guildId\":\"101\"}");
        verify(accessChanges, never()).onGuildEvent("MessageCreated", "{\"id\":\"1\"}");
    }

    @Test
    void theCacheTrustsTheFeedOnlyWhileItReadsTheGuildTopic() throws Exception {
        createTopic(messages, 1);

        start();
        await().atMost(Duration.ofSeconds(30)).until(() -> feed.partitions() == 1);
        verify(accessChanges, never()).feedStarted();

        createTopic(guilds, 1);
        verify(accessChanges, timeout(15_000)).feedStarted();

        feed.stop();
        verify(accessChanges, timeout(10_000)).feedStopped();
    }

    @Test
    void aTopicCreatedLaterIsReadFromItsBeginning() throws Exception {
        createTopic(messages, 2);

        start();
        await().atMost(Duration.ofSeconds(30)).until(() -> feed.partitions() == 2);
        createTopic(guilds, 1);
        send(guilds, "GuildCreated", "{\"guildId\":\"101\"}"); // likely before the feed sees the topic

        verify(dispatcher, timeout(15_000)).onGuildEvent("GuildCreated", "{\"guildId\":\"101\"}");
        await().atMost(Duration.ofSeconds(10)).until(feed::isAssigned);
    }

    @Test
    void anEventThatFailsDoesNotStopTheFeed() throws Exception {
        createTopic(messages, 1);
        createTopic(guilds, 1);
        org.mockito.Mockito.doThrow(new IllegalStateException("boom"))
                .when(dispatcher)
                .onMessageEvent("MessageCreated", "{\"bad\":true}");

        start();
        await().atMost(Duration.ofSeconds(30)).until(feed::isAssigned);
        send(messages, "MessageCreated", "{\"bad\":true}");
        send(messages, "MessageCreated", "{\"good\":true}");

        verify(dispatcher, timeout(10_000)).onMessageEvent("MessageCreated", "{\"good\":true}");
        verify(dispatcher, never()).onGuildEvent(anyString(), anyString());
    }

    private void start() {
        DefaultKafkaConsumerFactory<String, String> consumers = new DefaultKafkaConsumerFactory<>(
                Map.of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers()));
        RealtimeProperties properties =
                new RealtimeProperties(null, null, null, null, null, null, null, Duration.ofMillis(300));
        feed = new EventFeed(consumers, dispatcher, accessChanges, properties, messages, guilds);
        feed.start();
    }

    private static void createTopic(String name, int partitions) throws Exception {
        admin.createTopics(List.of(new NewTopic(name, partitions, (short) 1))).all().get();
    }

    private static void send(String topic, String eventType, String value) throws Exception {
        ProducerRecord<String, String> record = new ProducerRecord<>(topic, "k", value);
        record.headers().add("eventType", eventType.getBytes(StandardCharsets.UTF_8));
        producer.send(record).get();
    }
}
