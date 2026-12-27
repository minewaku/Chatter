package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.write.scylla;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.cql.PreparedStatement;
import com.datastax.oss.driver.api.core.cql.Row;
import com.minewaku.chatter.message.message.internal.model.Emoji;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.Reaction;
import com.minewaku.chatter.message.message.internal.model.ReactionSummary;
import com.minewaku.chatter.message.message.internal.port.repository.ReactionRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

/**
 * Reactions in ScyllaDB, one row per user, emoji and message, in the same partitions {@code (channel_id, bucket)} as
 * the messages (brief 018). Creates its table when it starts.
 *
 * <p>Adding and removing are conditional writes, so of two identical requests racing each other exactly one reports a
 * change and is announced. They need a keyspace without tablets, which is how {@code scripts/init.sh} creates it.
 */
@Component
public class ScyllaReactionRepository implements ReactionRepository {

    private static final String SCHEMA = """
            CREATE TABLE IF NOT EXISTS message_reaction (
                channel_id bigint,
                bucket int,
                message_id bigint,
                emoji text,
                user_id bigint,
                reacted_at timestamp,
                PRIMARY KEY ((channel_id, bucket), message_id, emoji, user_id)
            )""";

    private final CqlSession session;
    private final PreparedStatement insert;
    private final PreparedStatement delete;
    private final PreparedStatement selectEmoji;
    private final PreparedStatement selectRange;
    private final PreparedStatement selectUsers;
    private final PreparedStatement deleteMessage;
    private final PreparedStatement deletePartition;

    ScyllaReactionRepository(CqlSession session) {
        this.session = session;
        session.execute(SCHEMA);
        session.checkSchemaAgreement();
        this.insert = session.prepare("""
                INSERT INTO message_reaction (channel_id, bucket, message_id, emoji, user_id, reacted_at)
                VALUES (?, ?, ?, ?, ?, ?) IF NOT EXISTS""");
        this.delete = session.prepare("""
                DELETE FROM message_reaction
                WHERE channel_id = ? AND bucket = ? AND message_id = ? AND emoji = ? AND user_id = ? IF EXISTS""");
        this.selectEmoji = session.prepare("""
                SELECT emoji FROM message_reaction
                WHERE channel_id = ? AND bucket = ? AND message_id = ? GROUP BY emoji""");
        this.selectRange = session.prepare("""
                SELECT message_id, emoji, user_id, reacted_at FROM message_reaction
                WHERE channel_id = ? AND bucket = ? AND message_id >= ? AND message_id <= ?""");
        this.selectUsers = session.prepare("""
                SELECT user_id FROM message_reaction
                WHERE channel_id = ? AND bucket = ? AND message_id = ? AND emoji = ? AND user_id > ? LIMIT ?""");
        this.deleteMessage = session.prepare(
                "DELETE FROM message_reaction WHERE channel_id = ? AND bucket = ? AND message_id = ?");
        this.deletePartition = session.prepare("DELETE FROM message_reaction WHERE channel_id = ? AND bucket = ?");
    }

    @Override
    public boolean add(Reaction reaction) {
        return session.execute(insert.bind(
                        reaction.channelId().value(),
                        MessageBuckets.of(reaction.messageId()),
                        reaction.messageId().value(),
                        reaction.emoji().value(),
                        reaction.userId().value(),
                        reaction.reactedAt()))
                .wasApplied();
    }

    @Override
    public boolean remove(ChannelId channelId, MessageId messageId, Emoji emoji, UserId userId) {
        return session.execute(delete.bind(
                        channelId.value(),
                        MessageBuckets.of(messageId),
                        messageId.value(),
                        emoji.value(),
                        userId.value()))
                .wasApplied();
    }

    @Override
    public List<Emoji> emojiOf(ChannelId channelId, MessageId messageId) {
        List<Emoji> emoji = new ArrayList<>();
        for (Row row : session.execute(
                selectEmoji.bind(channelId.value(), MessageBuckets.of(messageId), messageId.value()))) {
            emoji.add(Emoji.of(row.getString("emoji")));
        }
        return emoji;
    }

    /** One query per bucket the messages fall in, over the range of ids they span there. */
    @Override
    public Map<MessageId, List<ReactionSummary>> summaries(
            ChannelId channelId, Collection<MessageId> messageIds, UserId viewer) {
        Map<Integer, Set<Long>> idsByBucket = new TreeMap<>();
        for (MessageId id : messageIds) {
            idsByBucket.computeIfAbsent(MessageBuckets.of(id), bucket -> new HashSet<>()).add(id.value());
        }
        Map<Long, Map<String, Tally>> tallies = new HashMap<>();
        idsByBucket.forEach((bucket, ids) -> {
            long first = ids.stream().mapToLong(Long::longValue).min().orElseThrow();
            long last = ids.stream().mapToLong(Long::longValue).max().orElseThrow();
            for (Row row : session.execute(selectRange.bind(channelId.value(), bucket, first, last))) {
                long messageId = row.getLong("message_id");
                if (ids.contains(messageId)) { // the range may cover messages that were not asked for
                    tallies.computeIfAbsent(messageId, id -> new HashMap<>())
                            .computeIfAbsent(row.getString("emoji"), Tally::new)
                            .count(row.getInstant("reacted_at"), row.getLong("user_id") == viewer.value());
                }
            }
        });
        Map<MessageId, List<ReactionSummary>> summaries = new HashMap<>();
        tallies.forEach((id, byEmoji) -> summaries.put(
                MessageId.of(id),
                byEmoji.values().stream().sorted(Tally.BY_FIRST_REACTION).map(Tally::toSummary).toList()));
        return summaries;
    }

    @Override
    public List<UserId> users(
            ChannelId channelId, MessageId messageId, Emoji emoji, UserId exclusiveAfter, int limit) {
        long after = exclusiveAfter == null ? 0 : exclusiveAfter.value(); // ids are positive
        List<UserId> users = new ArrayList<>();
        for (Row row : session.execute(selectUsers.bind(
                channelId.value(), MessageBuckets.of(messageId), messageId.value(), emoji.value(), after, limit))) {
            users.add(UserId.of(row.getLong("user_id")));
        }
        return users;
    }

    @Override
    public void deleteFor(ChannelId channelId, MessageId messageId) {
        session.execute(deleteMessage.bind(channelId.value(), MessageBuckets.of(messageId), messageId.value()));
    }

    @Override
    public void deleteAllIn(ChannelId channelId, Instant since, Instant until) {
        for (int bucket = MessageBuckets.of(since); bucket <= MessageBuckets.of(until); bucket++) {
            session.execute(deletePartition.bind(channelId.value(), bucket));
        }
    }

    /** Running count of one emoji on one message. */
    private static final class Tally {

        /** The emoji breaks ties, so the order is the same on every read. */
        static final Comparator<Tally> BY_FIRST_REACTION =
                Comparator.<Tally, Instant>comparing(tally -> tally.first).thenComparing(tally -> tally.emoji);

        private final String emoji;
        private Instant first = Instant.MAX;
        private int count;
        private boolean me;

        Tally(String emoji) {
            this.emoji = emoji;
        }

        void count(Instant reactedAt, boolean byViewer) {
            count++;
            me |= byViewer;
            if (reactedAt.isBefore(first)) {
                first = reactedAt;
            }
        }

        ReactionSummary toSummary() {
            return new ReactionSummary(Emoji.of(emoji), count, me);
        }
    }
}
