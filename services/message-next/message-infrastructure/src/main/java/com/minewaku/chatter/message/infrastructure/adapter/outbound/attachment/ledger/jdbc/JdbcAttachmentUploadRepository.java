package com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.ledger.jdbc;

import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** The upload ledger in Postgres. Every state change is one statement guarded by the state it starts from. */
@Component
public class JdbcAttachmentUploadRepository implements AttachmentUploadRepository {

    private static final String COLUMNS = """
            attachment_id, channel_id, owner_id, state, file_name, content_type, size, width, height, message_id,
            expires_at, delete_after, ticket_closed_at, created_at""";

    private static final String INSERT = "INSERT INTO attachment_upload (" + COLUMNS + ") VALUES ("
            + ":attachmentId, :channelId, :ownerId, :state, :fileName, :contentType, :size, :width, :height,"
            + " :messageId, :expiresAt, :deleteAfter, :ticketClosedAt, :createdAt)";

    private final JdbcClient jdbc;

    JdbcAttachmentUploadRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void insertAll(List<AttachmentUpload> uploads) {
        for (AttachmentUpload upload : uploads) {
            bind(jdbc.sql(INSERT), upload)
                    .update();
        }
    }

    @Override
    public Optional<AttachmentUpload> find(UserId ownerId, AttachmentId attachmentId) {
        return jdbc.sql("SELECT " + COLUMNS
                        + " FROM attachment_upload WHERE attachment_id = :attachmentId AND owner_id = :ownerId")
                .param("attachmentId", attachmentId.value())
                .param("ownerId", ownerId.value())
                .query(AttachmentUploadRowMapper.INSTANCE)
                .optional();
    }

    @Override
    public boolean markUploaded(UserId ownerId, Attachment verified, Instant expiresAt, Instant deleteAfter) {
        return jdbc.sql("""
                        UPDATE attachment_upload
                        SET state = 'UPLOADED', content_type = :contentType, size = :size, width = :width,
                            height = :height, expires_at = :expiresAt, delete_after = :deleteAfter
                        WHERE attachment_id = :attachmentId AND owner_id = :ownerId AND state = 'PENDING'
                        """)
                        .param("contentType", verified.contentType())
                        .param("size", verified.size())
                        .param("width", verified.width())
                        .param("height", verified.height())
                        .param("expiresAt", time(expiresAt))
                        .param("deleteAfter", time(deleteAfter))
                        .param("attachmentId", verified.id().value())
                        .param("ownerId", ownerId.value())
                        .update()
                > 0;
    }

    @Override
    public void discard(AttachmentId attachmentId) {
        jdbc.sql("""
                        UPDATE attachment_upload
                        SET state = 'DISCARDED', expires_at = NULL
                        WHERE attachment_id = :attachmentId AND state = 'PENDING'
                        """)
                .param("attachmentId", attachmentId.value())
                .update();
    }

    @Override
    public List<AttachmentUpload> claim(
            UserId ownerId,
            ChannelId channelId,
            Set<AttachmentId> attachmentIds,
            MessageId messageId,
            Instant now,
            Instant deleteAfter) {
        return jdbc.sql("UPDATE attachment_upload"
                        + " SET state = 'CLAIMED', message_id = :messageId, expires_at = NULL,"
                        + " delete_after = GREATEST(:deleteAfter, ticket_closed_at)"
                        + " WHERE attachment_id IN (:attachmentIds) AND owner_id = :ownerId AND channel_id = :channelId"
                        + " AND ((state = 'UPLOADED' AND expires_at > :now)"
                        + " OR (state = 'CLAIMED' AND message_id = :messageId))"
                        + " RETURNING " + COLUMNS)
                .param("messageId", messageId.value())
                .param("deleteAfter", time(deleteAfter))
                .param("attachmentIds", uuids(attachmentIds))
                .param("ownerId", ownerId.value())
                .param("channelId", channelId.value())
                .param("now", time(now))
                .query(AttachmentUploadRowMapper.INSTANCE)
                .list();
    }

    @Override
    public void deleteClaimed(MessageId messageId, Set<AttachmentId> attachmentIds, Instant now) {
        jdbc.sql("""
                        DELETE FROM attachment_upload
                        WHERE attachment_id IN (:attachmentIds) AND state = 'CLAIMED' AND message_id = :messageId
                          AND ticket_closed_at <= :now
                        """)
                .param("attachmentIds", uuids(attachmentIds))
                .param("messageId", messageId.value())
                .param("now", time(now))
                .update();
    }

    @Override
    @Transactional
    public void release(List<AttachmentUpload> rows) {
        for (AttachmentUpload row : rows) {
            // an existing row keeps the close of its ticket and is not due before it
            bind(jdbc.sql(INSERT + " ON CONFLICT (attachment_id) DO UPDATE SET state = EXCLUDED.state,"
                            + " message_id = EXCLUDED.message_id, expires_at = EXCLUDED.expires_at,"
                            + " delete_after = GREATEST(EXCLUDED.delete_after, attachment_upload.ticket_closed_at)"),
                            row)
                    .update();
        }
    }

    @Override
    public Optional<Instant> latestTicketClose(ChannelId channelId) {
        return jdbc.sql("SELECT ticket_closed_at FROM attachment_upload"
                        + " WHERE channel_id = :channelId AND ticket_closed_at IS NOT NULL"
                        + " ORDER BY ticket_closed_at DESC LIMIT 1")
                .param("channelId", channelId.value())
                .query(OffsetDateTime.class)
                .optional()
                .map(OffsetDateTime::toInstant);
    }

    @Override
    public Optional<AttachmentUpload> lockNextDue(Instant now) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM attachment_upload WHERE delete_after <= :now"
                        + " ORDER BY delete_after LIMIT 1 FOR UPDATE SKIP LOCKED")
                .param("now", time(now))
                .query(AttachmentUploadRowMapper.INSTANCE)
                .optional();
    }

    @Override
    public void postpone(AttachmentId attachmentId, Instant deleteAfter) {
        jdbc.sql("UPDATE attachment_upload SET delete_after = GREATEST(:deleteAfter, ticket_closed_at)"
                        + " WHERE attachment_id = :attachmentId")
                .param("deleteAfter", time(deleteAfter))
                .param("attachmentId", attachmentId.value())
                .update();
    }

    @Override
    public void delete(AttachmentId attachmentId) {
        jdbc.sql("DELETE FROM attachment_upload WHERE attachment_id = :attachmentId")
                .param("attachmentId", attachmentId.value())
                .update();
    }

    @Override
    public void deleteAllIn(ChannelId channelId) {
        jdbc.sql("DELETE FROM attachment_upload WHERE channel_id = :channelId")
                .param("channelId", channelId.value())
                .update();
    }

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec statement, AttachmentUpload row) {
        Attachment attachment = row.attachment();
        return statement
                .param("attachmentId", attachment.id().value())
                .param("channelId", row.channelId().value())
                .param("ownerId", row.ownerId().value())
                .param("state", row.state().name())
                .param("fileName", attachment.fileName())
                .param("contentType", attachment.contentType())
                .param("size", attachment.size())
                .param("width", attachment.width())
                .param("height", attachment.height())
                .param("messageId", row.messageId() == null ? null : row.messageId().value())
                .param("expiresAt", time(row.expiresAt()))
                .param("deleteAfter", time(row.deleteAfter()))
                .param("ticketClosedAt", time(row.ticketClosedAt()))
                .param("createdAt", time(row.createdAt()));
    }

    private static List<UUID> uuids(Set<AttachmentId> ids) {
        return ids.stream().map(AttachmentId::value).toList();
    }

    private static OffsetDateTime time(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
