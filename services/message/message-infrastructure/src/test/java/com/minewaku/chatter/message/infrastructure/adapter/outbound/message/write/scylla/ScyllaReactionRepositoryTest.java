package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.write.scylla;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.cql.Statement;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.message.id.snowflake.SnowflakeIds;
import com.minewaku.chatter.message.message.internal.model.Emoji;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.Reaction;
import com.minewaku.chatter.message.message.internal.model.ReactionSummary;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/** Conditional writes, summaries over several buckets, and deletion, against a real Scylla. */
class ScyllaReactionRepositoryTest {

    private static final Instant FIRST = Instant.parse("2026-02-01T00:00:00Z");
    private static final Emoji THUMB = Emoji.of("👍");
    private static final Emoji FIRE = Emoji.of("🔥");
    private static final UserId ALICE = UserId.of(1);
    private static final UserId BOB = UserId.of(2);
    private static final UserId CAROL = UserId.of(3);
    private static final AtomicLong CHANNELS = new AtomicLong(100);

    private static GenericContainer<?> scylla;
    private static CqlSession session;
    private static ScyllaReactionRepository repository;

    private final ChannelId channel = ChannelId.of(CHANNELS.incrementAndGet()); // its own for every test

    @BeforeAll
    static void start() {
        scylla = new GenericContainer<>("scylladb/scylla:6.2")
                .withCommand("--developer-mode=1", "--smp=1", "--memory=512M", "--overprovisioned=1")
                .withExposedPorts(9042)
                .waitingFor(Wait.forLogMessage(".*Starting listening for CQL clients.*", 1))
                .withStartupTimeout(Duration.ofMinutes(3));
        scylla.start();
        InetSocketAddress address = new InetSocketAddress(scylla.getHost(), scylla.getMappedPort(9042));
        try (CqlSession setup = CqlSession.builder()
                .addContactPoint(address)
                .withLocalDatacenter("datacenter1")
                .build()) {
            setup.execute("CREATE KEYSPACE IF NOT EXISTS message WITH replication = "
                    + "{'class': 'SimpleStrategy', 'replication_factor': 1}");
        }
        session = spy(CqlSession.builder()
                .addContactPoint(address)
                .withLocalDatacenter("datacenter1")
                .withKeyspace("message")
                .build());
        repository = new ScyllaReactionRepository(session);
    }

    @AfterAll
    static void stop() {
        session.close();
        scylla.stop();
    }

    @Test
    void onlyTheFirstAddAndTheFirstRemoveChangeAnything() {
        MessageId id = idAt(0);

        assertThat(add(id, THUMB, ALICE, 0)).isTrue();
        assertThat(add(id, THUMB, ALICE, 5)).isFalse();
        assertThat(repository.summaries(channel, List.of(id), ALICE).get(id))
                .containsExactly(new ReactionSummary(THUMB, 1, true));

        assertThat(repository.remove(channel, id, THUMB, ALICE)).isTrue();
        assertThat(repository.remove(channel, id, THUMB, ALICE)).isFalse();
        assertThat(repository.summaries(channel, List.of(id), ALICE)).isEmpty();
    }

    @Test
    void summariesAreInTheOrderOfEachEmojisFirstReaction() {
        MessageId id = idAt(0);
        add(id, THUMB, ALICE, 9);
        add(id, FIRE, CAROL, 3);
        add(id, THUMB, BOB, 1);

        assertThat(repository.summaries(channel, List.of(id), ALICE).get(id))
                .containsExactly(new ReactionSummary(THUMB, 2, true), new ReactionSummary(FIRE, 1, false));
    }

    @Test
    void aPageOverTwoBucketsTakesOneQueryEach() {
        MessageId older = idAt(0);
        MessageId between = MessageId.of(older.value() + 1);
        MessageId olderToo = MessageId.of(older.value() + 2);
        MessageId newer = idAt(15);
        add(older, THUMB, ALICE, 0);
        add(between, THUMB, ALICE, 0);
        add(newer, FIRE, BOB, 0);
        clearInvocations(session);

        var summaries = repository.summaries(channel, List.of(newer, olderToo, older), BOB);

        assertThat(summaries).containsOnlyKeys(older, newer); // one was not asked for, one has no reactions
        assertThat(summaries.get(older)).containsExactly(new ReactionSummary(THUMB, 1, false));
        assertThat(summaries.get(newer)).containsExactly(new ReactionSummary(FIRE, 1, true));
        verify(session, times(2)).execute(any(Statement.class));
    }

    @Test
    void emojiOfNamesEachEmojiOnce() {
        MessageId id = idAt(0);
        add(id, THUMB, ALICE, 0);
        add(id, THUMB, BOB, 0);
        add(id, FIRE, BOB, 0);
        add(MessageId.of(id.value() + 1), Emoji.of("❤"), BOB, 0);

        assertThat(repository.emojiOf(channel, id)).containsExactlyInAnyOrder(THUMB, FIRE);
    }

    @Test
    void usersPageByIdAfterTheLast() {
        MessageId id = idAt(0);
        add(id, THUMB, CAROL, 0);
        add(id, THUMB, ALICE, 1);
        add(id, THUMB, BOB, 2);
        add(id, FIRE, UserId.of(4), 3);

        assertThat(repository.users(channel, id, THUMB, null, 2)).containsExactly(ALICE, BOB);
        assertThat(repository.users(channel, id, THUMB, BOB, 2)).containsExactly(CAROL);
    }

    @Test
    void deletingForAMessageLeavesTheOthers() {
        MessageId doomed = idAt(0);
        MessageId kept = MessageId.of(doomed.value() + 1);
        add(doomed, THUMB, ALICE, 0);
        add(kept, THUMB, ALICE, 0);

        repository.deleteFor(channel, doomed);

        assertThat(repository.summaries(channel, List.of(doomed, kept), ALICE)).containsOnlyKeys(kept);
    }

    @Test
    void purgingAChannelRemovesEveryBucket() {
        MessageId older = idAt(3);
        MessageId newer = idAt(40);
        add(older, THUMB, ALICE, 0);
        add(newer, FIRE, BOB, 0);

        repository.deleteAllIn(channel, FIRST, FIRST.plus(Duration.ofDays(60)));

        assertThat(repository.summaries(channel, List.of(older, newer), ALICE)).isEmpty();
    }

    private boolean add(MessageId id, Emoji emoji, UserId user, int second) {
        return repository.add(new Reaction(channel, id, emoji, user, FIRST.plusSeconds(second)));
    }

    private static MessageId idAt(int day) {
        Instant instant = FIRST.plus(Duration.ofDays(day));
        return MessageId.of((instant.toEpochMilli() - SnowflakeIds.EPOCH.toEpochMilli()) << 22);
    }
}
