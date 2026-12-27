package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.write.scylla;

import com.datastax.oss.driver.api.core.CqlIdentifier;
import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.cql.PreparedStatement;
import com.datastax.oss.driver.api.core.cql.Row;
import com.datastax.oss.driver.api.core.data.UdtValue;
import com.datastax.oss.driver.api.core.type.UserDefinedType;
import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageContent;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Messages in ScyllaDB, one row per message in the partition {@code (channel_id, bucket)}, attachments inside the
 * row (spec 015 research R6). Creates its tables when it starts; the keyspace comes from the infrastructure.
 *
 * <p>{@code channel_bucket} lists the buckets of a channel that ever held a message (research R15), so a page of
 * history only reads partitions that can have rows and a quiet channel costs no run of empty reads. The bucket is
 * indexed <em>before</em> the message is written: a crash in between leaves an empty bucket in the index, which costs
 * one empty read, never a message that history cannot find. A bucket stays indexed after its messages are deleted.
 */
@Component
public class ScyllaMessageRepository implements MessageRepository {

    private static final List<String> SCHEMA = List.of(
            """
            CREATE TYPE IF NOT EXISTS attachment (
                id uuid, file_name text, content_type text, size bigint, width int, height int)""",
            """
            CREATE TABLE IF NOT EXISTS message (
                channel_id bigint,
                bucket int,
                id bigint,
                author_id bigint,
                content text,
                reply_to bigint,
                attachments list<frozen<attachment>>,
                edited_at timestamp,
                PRIMARY KEY ((channel_id, bucket), id)
            ) WITH CLUSTERING ORDER BY (id DESC)""",
            """
            CREATE TABLE IF NOT EXISTS channel_bucket (
                channel_id bigint,
                bucket int,
                PRIMARY KEY (channel_id, bucket)
            ) WITH CLUSTERING ORDER BY (bucket DESC)""");

    private static final String COLUMNS = "id, author_id, content, reply_to, attachments, edited_at";

    /** How many bucket numbers one index read returns; a page usually needs only the first one or two. */
    private static final int BUCKETS_PER_LOOKUP = 8;

    /** Channels whose current bucket is known to be indexed; cleared when it grows past this, then refilled. */
    private static final int MAX_REMEMBERED_CHANNELS = 10_000;

    private final CqlSession session;
    private final UserDefinedType attachmentType;
    private final PreparedStatement insert;
    private final PreparedStatement select;
    private final PreparedStatement selectBefore;
    private final PreparedStatement selectAfter;
    private final PreparedStatement delete;
    private final PreparedStatement deletePartition;
    private final PreparedStatement indexBucket;
    private final PreparedStatement bucketsDown;
    private final PreparedStatement bucketsUp;
    private final PreparedStatement deleteIndex;
    private final Map<Long, Integer> indexedBuckets = new ConcurrentHashMap<>();

    ScyllaMessageRepository(CqlSession session) {
        this.session = session;
        CqlIdentifier keyspace = session.getKeyspace()
                .orElseThrow(() -> new IllegalStateException("set spring.cassandra.keyspace-name"));
        SCHEMA.forEach(session::execute);
        session.checkSchemaAgreement();
        this.attachmentType = session.refreshSchema()
                .getKeyspace(keyspace)
                .flatMap(metadata -> metadata.getUserDefinedType("attachment"))
                .orElseThrow(() -> new IllegalStateException("type attachment was not created"));
        this.insert = session.prepare("""
                INSERT INTO message (channel_id, bucket, id, author_id, content, reply_to, attachments, edited_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""");
        this.select = session.prepare(
                "SELECT " + COLUMNS + " FROM message WHERE channel_id = ? AND bucket = ? AND id = ?");
        this.selectBefore = session.prepare(
                "SELECT " + COLUMNS + " FROM message WHERE channel_id = ? AND bucket = ? AND id < ? LIMIT ?");
        this.selectAfter = session.prepare("SELECT " + COLUMNS
                + " FROM message WHERE channel_id = ? AND bucket = ? AND id > ? ORDER BY id ASC LIMIT ?");
        this.delete = session.prepare("DELETE FROM message WHERE channel_id = ? AND bucket = ? AND id = ?");
        this.deletePartition = session.prepare("DELETE FROM message WHERE channel_id = ? AND bucket = ?");
        this.indexBucket = session.prepare("INSERT INTO channel_bucket (channel_id, bucket) VALUES (?, ?)");
        this.bucketsDown = session.prepare(
                "SELECT bucket FROM channel_bucket WHERE channel_id = ? AND bucket <= ? LIMIT ?");
        this.bucketsUp = session.prepare(
                "SELECT bucket FROM channel_bucket WHERE channel_id = ? AND bucket >= ? ORDER BY bucket ASC LIMIT ?");
        this.deleteIndex = session.prepare("DELETE FROM channel_bucket WHERE channel_id = ?");
    }

    @Override
    public void save(Message message) {
        long channelId = message.channelId().value();
        int bucket = MessageBuckets.of(message.id());
        index(channelId, bucket);
        List<UdtValue> attachments = message.attachments().stream().map(this::toUdt).toList();
        session.execute(insert.bind(
                channelId,
                bucket,
                message.id().value(),
                message.authorId().value(),
                message.content().value(),
                message.replyTo() == null ? null : message.replyTo().value(),
                attachments,
                message.editedAt()));
    }

    @Override
    public Optional<Message> find(ChannelId channelId, MessageId messageId) {
        Row row = session.execute(select.bind(channelId.value(), MessageBuckets.of(messageId), messageId.value()))
                .one();
        return Optional.ofNullable(row).map(found -> toMessage(channelId, found));
    }

    /** Walks the indexed buckets downwards from the one holding {@code exclusiveUpper}, or from the newest. */
    @Override
    public List<Message> readBefore(ChannelId channelId, MessageId exclusiveUpper, int limit) {
        long bound = exclusiveUpper == null ? Long.MAX_VALUE : exclusiveUpper.value();
        int from = exclusiveUpper == null ? Integer.MAX_VALUE : MessageBuckets.of(exclusiveUpper);
        List<Message> page = new ArrayList<>(limit);
        while (page.size() < limit) {
            List<Integer> buckets = buckets(bucketsDown, channelId, from);
            for (int bucket : buckets) {
                readInto(page, channelId, selectBefore, bucket, bound, limit);
                if (page.size() == limit) {
                    break;
                }
            }
            if (buckets.size() < BUCKETS_PER_LOOKUP) {
                break;
            }
            from = buckets.getLast() - 1;
        }
        return page;
    }

    /** Walks the indexed buckets upwards, oldest first, so the page is the run right after the anchor. */
    @Override
    public List<Message> readAfter(ChannelId channelId, MessageId exclusiveLower, int limit) {
        long bound = exclusiveLower.value();
        int from = MessageBuckets.of(exclusiveLower);
        List<Message> page = new ArrayList<>(limit);
        while (page.size() < limit) {
            List<Integer> buckets = buckets(bucketsUp, channelId, from);
            for (int bucket : buckets) {
                readInto(page, channelId, selectAfter, bucket, bound, limit);
                if (page.size() == limit) {
                    break;
                }
            }
            if (buckets.size() < BUCKETS_PER_LOOKUP) {
                break;
            }
            from = buckets.getLast() + 1;
        }
        Collections.reverse(page);
        return page;
    }

    @Override
    public void delete(ChannelId channelId, MessageId messageId) {
        session.execute(delete.bind(channelId.value(), MessageBuckets.of(messageId), messageId.value()));
    }

    /**
     * Deletes every bucket from {@code since} to {@code until}, indexed or not, so rows written before the index
     * existed go too; the index goes last, so a failure part-way leaves it for the repeat.
     */
    @Override
    public void deleteAllIn(ChannelId channelId, Instant since, Instant until) {
        for (int bucket = MessageBuckets.of(since); bucket <= MessageBuckets.of(until); bucket++) {
            session.execute(deletePartition.bind(channelId.value(), bucket));
        }
        session.execute(deleteIndex.bind(channelId.value()));
        indexedBuckets.remove(channelId.value());
    }

    /** Writes the index row unless this instance already wrote it; writing it twice is harmless. */
    private void index(long channelId, int bucket) {
        Integer known = indexedBuckets.get(channelId);
        if (known != null && known == bucket) {
            return;
        }
        session.execute(indexBucket.bind(channelId, bucket));
        if (indexedBuckets.size() >= MAX_REMEMBERED_CHANNELS) {
            indexedBuckets.clear();
        }
        indexedBuckets.put(channelId, bucket);
    }

    private List<Integer> buckets(PreparedStatement statement, ChannelId channelId, int from) {
        List<Integer> buckets = new ArrayList<>(BUCKETS_PER_LOOKUP);
        for (Row row : session.execute(statement.bind(channelId.value(), from, BUCKETS_PER_LOOKUP))) {
            buckets.add(row.getInt("bucket"));
        }
        return buckets;
    }

    private void readInto(
            List<Message> page, ChannelId channelId, PreparedStatement statement, int bucket, long bound, int limit) {
        for (Row row : session.execute(statement.bind(channelId.value(), bucket, bound, limit - page.size()))) {
            page.add(toMessage(channelId, row));
        }
    }

    private UdtValue toUdt(Attachment attachment) {
        return attachmentType.newValue(
                attachment.id().value(),
                attachment.fileName(),
                attachment.contentType(),
                attachment.size(),
                attachment.width(),
                attachment.height());
    }

    private static Message toMessage(ChannelId channelId, Row row) {
        List<Attachment> attachments = row.getList("attachments", UdtValue.class).stream()
                .map(ScyllaMessageRepository::toAttachment)
                .toList();
        long replyTo = row.getLong("reply_to");
        return new Message(
                MessageId.of(row.getLong("id")),
                channelId,
                UserId.of(row.getLong("author_id")),
                MessageContent.of(row.getString("content")),
                row.isNull("reply_to") ? null : MessageId.of(replyTo),
                attachments,
                row.getInstant("edited_at"));
    }

    private static Attachment toAttachment(UdtValue value) {
        return new Attachment(
                new AttachmentId(value.getUuid("id")),
                value.getString("file_name"),
                value.getString("content_type"),
                value.getLong("size"),
                value.isNull("width") ? null : value.getInt("width"),
                value.isNull("height") ? null : value.getInt("height"));
    }
}
