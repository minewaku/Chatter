package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.write.scylla;

import static org.assertj.core.api.Assertions.assertThat;

import com.datastax.oss.driver.api.core.CqlSession;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.message.id.snowflake.SnowflakeIds;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageContent;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * History paging over the bucket index. The messages sit fifteen days apart, so every one is in its own bucket with
 * an empty bucket between most of them, and there are more buckets than one index read returns.
 */
class ScyllaMessageRepositoryHistoryTest {

    private static final ChannelId CHANNEL = ChannelId.of(42);
    private static final ChannelId OTHER = ChannelId.of(43);
    private static final Instant FIRST = Instant.parse("2026-02-01T00:00:00Z");
    private static final int COUNT = 20;

    private static GenericContainer<?> scylla;
    private static CqlSession session;
    private static ScyllaMessageRepository repository;
    private static final List<MessageId> IDS = new ArrayList<>(); // oldest first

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
        session = CqlSession.builder()
                .addContactPoint(address)
                .withLocalDatacenter("datacenter1")
                .withKeyspace("message")
                .build();
        repository = new ScyllaMessageRepository(session);
        for (int i = 0; i < COUNT; i++) {
            MessageId id = idAt(FIRST.plus(Duration.ofDays(15L * i)));
            IDS.add(id);
            repository.save(message(CHANNEL, id));
        }
        repository.save(message(OTHER, idAt(FIRST.plus(Duration.ofDays(1)))));
    }

    @AfterAll
    static void stop() {
        session.close();
        scylla.stop();
    }

    @Test
    void newestPageWalksBackAcrossBuckets() {
        assertThat(ids(repository.readBefore(CHANNEL, null, 12))).containsExactlyElementsOf(newestFirst(8, 20));
    }

    @Test
    void pagingBackwardsReachesEveryMessageOnce() {
        List<MessageId> seen = new ArrayList<>();
        MessageId before = null;
        while (true) {
            List<Message> page = repository.readBefore(CHANNEL, before, 3);
            seen.addAll(ids(page));
            if (page.size() < 3) {
                break;
            }
            before = page.getLast().id();
        }
        assertThat(seen).containsExactlyElementsOf(newestFirst(0, 20));
    }

    @Test
    void afterReturnsTheRunRightAfterTheAnchorNewestFirst() {
        assertThat(ids(repository.readAfter(CHANNEL, IDS.get(2), 10))).containsExactlyElementsOf(newestFirst(3, 13));
    }

    @Test
    void afterTheNewestIsEmpty() {
        assertThat(repository.readAfter(CHANNEL, IDS.getLast(), 10)).isEmpty();
    }

    @Test
    void beforeAnIdInsideABucketExcludesIt() {
        MessageId anchor = IDS.get(5);
        assertThat(ids(repository.readBefore(CHANNEL, anchor, 2))).containsExactly(IDS.get(4), IDS.get(3));
    }

    @Test
    void anotherChannelIsNotMixedIn() {
        assertThat(repository.readBefore(OTHER, null, 50)).hasSize(1);
    }

    @Test
    void purgeRemovesTheMessagesAndTheIndex() {
        ChannelId doomed = ChannelId.of(44);
        Instant created = FIRST;
        repository.save(message(doomed, idAt(created.plus(Duration.ofDays(3)))));
        repository.save(message(doomed, idAt(created.plus(Duration.ofDays(40)))));

        repository.deleteAllIn(doomed, created, created.plus(Duration.ofDays(60)));

        assertThat(repository.readBefore(doomed, null, 50)).isEmpty();
        assertThat(session.execute("SELECT bucket FROM channel_bucket WHERE channel_id = 44").all())
                .isEmpty();
    }

    /** {@code IDS[from, to)}, newest first. */
    private static List<MessageId> newestFirst(int from, int to) {
        return new ArrayList<>(IDS.subList(from, to)).reversed();
    }

    private static List<MessageId> ids(List<Message> messages) {
        return messages.stream().map(Message::id).toList();
    }

    private static MessageId idAt(Instant instant) {
        return MessageId.of((instant.toEpochMilli() - SnowflakeIds.EPOCH.toEpochMilli()) << 22);
    }

    private static Message message(ChannelId channelId, MessageId id) {
        return new Message(id, channelId, UserId.of(7), MessageContent.of("hello"), null, List.of(), null);
    }
}
