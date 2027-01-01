package com.minewaku.chatter.message.presentation.realtime.fanout;

import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.testcontainers.kafka.ConfluentKafkaContainer;

/** Every instance reads every partition, from the end, and goes on after an outage or an event that fails. */
class RealtimeEventListenerTest {

    private static final ConfluentKafkaContainer KAFKA = new ConfluentKafkaContainer("confluentinc/cp-kafka:7.6.0");

    private static Admin admin;
    private static KafkaProducer<String, String> producer;

    private final RealtimeDispatcher dispatcher = mock(RealtimeDispatcher.class);
    private final AccessCacheInvalidator accessCache = mock(AccessCacheInvalidator.class);
    private final String messages = "messages-" + UUID.randomUUID();
    private final String guilds = "guilds-" + UUID.randomUUID();
    private ConfigurableApplicationContext instance;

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
        if (instance != null) {
            instance.close();
        }
    }

    @Test
    void readsNewEventsOfBothTopicsAndNotOldOnes() throws Exception {
        createTopic(messages, 3);
        createTopic(guilds, 3);
        send(messages, "MessageCreated", "{\"old\":true}");

        start();
        send(messages, "MessageCreated", "{\"id\":\"1\"}");
        send(guilds, "MemberRemoved", "{\"guildId\":\"101\"}");

        verify(dispatcher, timeout(10_000)).onMessageEvent("MessageCreated", "{\"id\":\"1\"}");
        verify(dispatcher, timeout(10_000)).onGuildEvent("MemberRemoved", "{\"guildId\":\"101\"}");
        verify(dispatcher, never()).onMessageEvent("MessageCreated", "{\"old\":true}");
        verify(accessCache).onGuildEvent("MemberRemoved", "{\"guildId\":\"101\"}");
        verify(accessCache, never()).onGuildEvent("MessageCreated", "{\"id\":\"1\"}");
    }

    @Test
    void everyInstanceReadsEveryEvent() throws Exception {
        createTopic(messages, 3);
        createTopic(guilds, 3);
        RealtimeDispatcher otherDispatcher = mock(RealtimeDispatcher.class);

        start();
        try (ConfigurableApplicationContext other = startInstance(otherDispatcher)) {
            send(messages, "TypingStarted", "{\"id\":\"1\"}");

            verify(dispatcher, timeout(10_000)).onMessageEvent("TypingStarted", "{\"id\":\"1\"}");
            verify(otherDispatcher, timeout(10_000)).onMessageEvent("TypingStarted", "{\"id\":\"1\"}");
        }
    }

    @Test
    void anOutageLosesNoEvents() throws Exception {
        createTopic(messages, 1);
        createTopic(guilds, 1);
        start();
        send(guilds, "MemberRemoved", "{\"guildId\":\"1\"}");
        verify(dispatcher, timeout(10_000)).onGuildEvent("MemberRemoved", "{\"guildId\":\"1\"}");

        KAFKA.getDockerClient().pauseContainerCmd(KAFKA.getContainerId()).exec();
        try {
            Thread.sleep(Duration.ofSeconds(15));
        } finally {
            KAFKA.getDockerClient().unpauseContainerCmd(KAFKA.getContainerId()).exec();
        }
        send(guilds, "MemberRemoved", "{\"guildId\":\"2\"}"); // as soon as Kafka is back

        verify(dispatcher, timeout(60_000)).onGuildEvent("MemberRemoved", "{\"guildId\":\"2\"}");
    }

    @Test
    void anEventThatFailsDoesNotStopTheFeed() throws Exception {
        createTopic(messages, 1);
        createTopic(guilds, 1);
        org.mockito.Mockito.doThrow(new IllegalStateException("boom"))
                .when(dispatcher)
                .onMessageEvent("MessageCreated", "{\"bad\":true}");

        start();
        send(messages, "MessageCreated", "{\"bad\":true}");
        send(messages, "MessageCreated", "{\"good\":true}");

        verify(dispatcher, timeout(10_000)).onMessageEvent("MessageCreated", "{\"good\":true}");
        verify(dispatcher, never()).onGuildEvent(anyString(), anyString());
    }

    private void start() {
        instance = startInstance(dispatcher);
    }

    /** The listener as one instance of the service runs it; returns once it holds every partition. */
    private ConfigurableApplicationContext startInstance(RealtimeDispatcher dispatcher) {
        ConfigurableApplicationContext context = new SpringApplicationBuilder(Config.class)
                .web(WebApplicationType.NONE)
                .initializers(c -> {
                    ((GenericApplicationContext) c).registerBean(RealtimeDispatcher.class, () -> dispatcher);
                    ((GenericApplicationContext) c).registerBean(AccessCacheInvalidator.class, () -> accessCache);
                })
                .properties(Map.of(
                        "spring.kafka.bootstrap-servers", KAFKA.getBootstrapServers(),
                        "message.messaging.messages-topic", messages,
                        "message.messaging.guild-topic", guilds))
                .run();
        MessageListenerContainer container = context.getBean(KafkaListenerEndpointRegistry.class)
                .getListenerContainer(RealtimeEventListener.LISTENER_ID);
        await().atMost(Duration.ofSeconds(30)).until(() -> isReading(container));
        return context;
    }

    private boolean isReading(MessageListenerContainer container) throws Exception {
        int partitions = admin.describeTopics(List.of(messages, guilds)).allTopicNames().get().values().stream()
                .mapToInt(topic -> topic.partitions().size())
                .sum();
        var assigned = container.getAssignedPartitions();
        if (assigned == null || assigned.size() != partitions) {
            return false;
        }
        // Spring commits the starting offsets once the positions are fixed
        return admin.listConsumerGroupOffsets(container.getGroupId())
                        .partitionsToOffsetAndMetadata()
                        .get()
                        .size()
                == partitions;
    }

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration(KafkaAutoConfiguration.class)
    @Import(RealtimeEventListener.class)
    static class Config {}

    private static void createTopic(String name, int partitions) throws Exception {
        admin.createTopics(List.of(new NewTopic(name, partitions, (short) 1))).all().get();
    }

    private static void send(String topic, String eventType, String value) throws Exception {
        ProducerRecord<String, String> record = new ProducerRecord<>(topic, "k", value);
        record.headers().add("eventType", eventType.getBytes(StandardCharsets.UTF_8));
        producer.send(record).get();
    }
}
