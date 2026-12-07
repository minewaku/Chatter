package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.presence.redis;

import static org.assertj.core.api.Assertions.assertThat;

import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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

/** The presence scripts against a real Redis: each status change is seen by exactly one call. */
class RedisPresenceStoreTest {

    private static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7")).withExposedPorts(6379);
    private static final Instant T0 = Instant.parse("2026-12-07T10:00:00Z");
    private static final UserId ALICE = UserId.of(7);
    private static final UserId BOB = UserId.of(8);

    private static LettuceConnectionFactory factory;
    private static StringRedisTemplate redis;
    private RedisPresenceStore store;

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
        store = new RedisPresenceStore(redis);
    }

    @Test
    void onlyTheFirstSessionComesOnlineAndOnlyTheLastGoesOffline() {
        assertThat(store.touch(ALICE, "s1", T0.plusSeconds(90), T0)).isTrue();
        assertThat(store.touch(ALICE, "s1", T0.plusSeconds(120), T0.plusSeconds(30))).isFalse(); // a heartbeat
        assertThat(store.touch(ALICE, "s2", T0.plusSeconds(90), T0)).isFalse();

        assertThat(store.leave(ALICE, "s1", T0.plusSeconds(40))).isFalse();
        assertThat(store.leave(ALICE, "s2", T0.plusSeconds(41))).isTrue();
        assertThat(store.leave(ALICE, "s2", T0.plusSeconds(42))).isFalse(); // closing twice
        assertThat(redis.hasKey(SESSIONS_KEY)).isFalse();
    }

    @Test
    void theUserKeyOutlivesItsLatestSession() {
        store.touch(ALICE, "s1", T0.plusSeconds(90), T0);

        long ttl = redis.getExpire(RedisPresenceStore.userKey(ALICE));
        assertThat(ttl).isBetween(90 + RedisPresenceStore.KEY_SLACK.toSeconds() - 5, 90 + RedisPresenceStore.KEY_SLACK.toSeconds());
    }

    @Test
    void onlineCountsOnlySessionsNotExpired() {
        store.touch(ALICE, "s1", T0.plusSeconds(90), T0);
        store.touch(BOB, "s1", T0.plusSeconds(10), T0);

        assertThat(store.online(List.of(ALICE, BOB, UserId.of(9)), T0.plusSeconds(5))).containsExactlyInAnyOrder(ALICE, BOB);
        assertThat(store.online(List.of(ALICE, BOB), T0.plusSeconds(10))).containsExactly(ALICE);
        assertThat(store.online(List.of(), T0)).isEmpty();
    }

    @Test
    void theSweepGoesOfflineOncePerUserWhoseSessionsAllExpired() {
        store.touch(ALICE, "s1", T0.plusSeconds(90), T0); // a crashed instance held both
        store.touch(ALICE, "s2", T0.plusSeconds(91), T0);
        store.touch(BOB, "s1", T0.plusSeconds(90), T0);
        store.touch(BOB, "s2", T0.plusSeconds(200), T0); // still alive elsewhere

        assertThat(store.expire(T0.plusSeconds(100), 100)).containsExactly(ALICE);
        assertThat(store.expire(T0.plusSeconds(100), 100)).isEmpty();
        assertThat(store.online(List.of(ALICE, BOB), T0.plusSeconds(100))).containsExactly(BOB);
    }

    @Test
    void theSweepIsBoundedAndPicksUpTheRestNextTime() {
        for (int user = 1; user <= 5; user++) {
            store.touch(UserId.of(user), "s", T0.plusSeconds(10), T0);
        }

        assertThat(store.expire(T0.plusSeconds(20), 3)).hasSize(3);
        assertThat(store.expire(T0.plusSeconds(20), 3)).hasSize(2);
    }

    @Test
    void aSessionRenewedAfterItExpiredComesOnlineAgain() {
        store.touch(ALICE, "s1", T0.plusSeconds(90), T0);

        // the instance stalled past the lifetime, then the heartbeat arrives before any sweep
        assertThat(store.touch(ALICE, "s1", T0.plusSeconds(200), T0.plusSeconds(110))).isTrue();
        assertThat(store.expire(T0.plusSeconds(120), 100)).isEmpty();
    }

    @Test
    void concurrentFirstSessionsComeOnlineOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Boolean>> calls = java.util.stream.IntStream.range(0, 8)
                    .<Callable<Boolean>>mapToObj(i -> () -> store.touch(ALICE, "s" + i, T0.plusSeconds(90), T0))
                    .toList();
            long cameOnline = 0;
            for (Future<Boolean> result : pool.invokeAll(calls)) {
                cameOnline += result.get() ? 1 : 0;
            }
            assertThat(cameOnline).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private static final String SESSIONS_KEY = RedisPresenceStore.SESSIONS;
}
