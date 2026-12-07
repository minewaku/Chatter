package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.typing.redis;

import static org.assertj.core.api.Assertions.assertThat;

import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/** One typing announcement per user and channel in each interval. */
class RedisTypingThrottleTest {

    private static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7")).withExposedPorts(6379);
    private static final UserId ALICE = UserId.of(7);
    private static final UserId BOB = UserId.of(8);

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

    @Test
    void oncePerIntervalPerUserAndChannel() throws Exception {
        RedisTypingThrottle throttle = new RedisTypingThrottle(redis);
        Duration interval = Duration.ofMillis(300);

        assertThat(throttle.tryAcquire(ALICE, ChannelId.of(1), interval)).isTrue();
        assertThat(throttle.tryAcquire(ALICE, ChannelId.of(1), interval)).isFalse();
        assertThat(throttle.tryAcquire(BOB, ChannelId.of(1), interval)).isTrue();
        assertThat(throttle.tryAcquire(ALICE, ChannelId.of(2), interval)).isTrue();
        assertThat(redis.hasKey("message:typing:1:7")).isTrue();
        Thread.sleep(500);
        assertThat(throttle.tryAcquire(ALICE, ChannelId.of(1), interval)).isTrue();
    }
}
