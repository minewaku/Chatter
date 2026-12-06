package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.dedup.redis;

import static org.assertj.core.api.Assertions.assertThat;

import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.SendNonce;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/** Research R7: the first reservation of a nonce wins, a retry gets its id, and the reservation expires. */
class RedisSendDeduplicationTest {

    private static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7")).withExposedPorts(6379);
    private static final ChannelId CHANNEL = ChannelId.of(200);
    private static final UserId AUTHOR = UserId.of(2);
    private static final SendNonce NONCE = SendNonce.of("n1");

    private static LettuceConnectionFactory factory;
    private static StringRedisTemplate redis;

    @BeforeAll
    static void start() {
        REDIS.start();
        factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379)));
        factory.afterPropertiesSet();
        redis = new StringRedisTemplate(factory);
        redis.afterPropertiesSet();
    }

    @AfterAll
    static void stop() {
        factory.destroy();
        REDIS.stop();
    }

    @BeforeEach
    void flush() {
        redis.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
    }

    @Test
    void theFirstReservationWinsAndARetryGetsItsId() {
        RedisSendDeduplication dedup = new RedisSendDeduplication(redis, Duration.ofMinutes(10));

        assertThat(dedup.reserve(CHANNEL, AUTHOR, NONCE, MessageId.of(100))).isEmpty();
        assertThat(dedup.reserve(CHANNEL, AUTHOR, NONCE, MessageId.of(101))).contains(MessageId.of(100));
        assertThat(redis.opsForValue().get("message:nonce:200:2:n1")).isEqualTo("100");
        assertThat(redis.getExpire("message:nonce:200:2:n1")).isBetween(590L, 600L);
    }

    @Test
    void theSameNonceOfAnotherAuthorOrChannelIsAnotherSend() {
        RedisSendDeduplication dedup = new RedisSendDeduplication(redis, Duration.ofMinutes(10));

        dedup.reserve(CHANNEL, AUTHOR, NONCE, MessageId.of(100));

        assertThat(dedup.reserve(CHANNEL, UserId.of(3), NONCE, MessageId.of(101))).isEmpty();
        assertThat(dedup.reserve(ChannelId.of(201), AUTHOR, NONCE, MessageId.of(102))).isEmpty();
    }

    @Test
    void anExpiredReservationCanBeTakenAgain() throws Exception {
        RedisSendDeduplication dedup = new RedisSendDeduplication(redis, Duration.ofMillis(200));

        dedup.reserve(CHANNEL, AUTHOR, NONCE, MessageId.of(100));
        Thread.sleep(400);

        assertThat(dedup.reserve(CHANNEL, AUTHOR, NONCE, MessageId.of(101))).isEmpty();
    }
}
