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
import com.minewaku.chatter.message.message.internal.port.MessageLog;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Messages in ScyllaDB, one row per message in the partition {@code (channel_id, bucket)}, attachments inside the
 * row (spec 015 research R6). Creates its tables when it starts; the keyspace comes from the infrastructure. Every
 * call is a single-partition statement; a channel purge deletes one partition per bucket.
 */
@Component
public class ScyllaMessageLog implements MessageLog {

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
            ) WITH CLUSTERING ORDER BY (id DESC)""");

    private final CqlSession session;
    private final UserDefinedType attachmentType;
    private final PreparedStatement insert;
    private final PreparedStatement select;
    private final PreparedStatement delete;
    private final PreparedStatement deletePartition;

    ScyllaMessageLog(CqlSession session) {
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
        this.select = session.prepare("""
                SELECT id, author_id, content, reply_to, attachments, edited_at FROM message
                WHERE channel_id = ? AND bucket = ? AND id = ?""");
        this.delete = session.prepare("DELETE FROM message WHERE channel_id = ? AND bucket = ? AND id = ?");
        this.deletePartition = session.prepare("DELETE FROM message WHERE channel_id = ? AND bucket = ?");
    }

    @Override
    public void append(Message message) {
        List<UdtValue> attachments = message.attachments().stream().map(this::toUdt).toList();
        session.execute(insert.bind(
                message.channelId().value(),
                MessageBuckets.of(message.id()),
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

    @Override
    public void delete(ChannelId channelId, MessageId messageId) {
        session.execute(delete.bind(channelId.value(), MessageBuckets.of(messageId), messageId.value()));
    }

    @Override
    public void deleteAllIn(ChannelId channelId, Instant since, Instant until) {
        for (int bucket = MessageBuckets.of(since); bucket <= MessageBuckets.of(until); bucket++) {
            session.execute(deletePartition.bind(channelId.value(), bucket));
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
                .map(ScyllaMessageLog::toAttachment)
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
