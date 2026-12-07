package com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.ledger.jdbc;

import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.UploadState;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;

/** Reads one {@code attachment_upload} row. The row was validated when it was written, so it is rebuilt as is. */
final class AttachmentUploadRowMapper implements RowMapper<AttachmentUpload> {

    static final AttachmentUploadRowMapper INSTANCE = new AttachmentUploadRowMapper();

    private AttachmentUploadRowMapper() {}

    @Override
    public AttachmentUpload mapRow(ResultSet rs, int rowNum) throws SQLException {
        Attachment attachment = new Attachment(
                new AttachmentId(rs.getObject("attachment_id", UUID.class)),
                rs.getString("file_name"),
                rs.getString("content_type"),
                rs.getLong("size"),
                rs.getObject("width", Integer.class),
                rs.getObject("height", Integer.class));
        Long messageId = rs.getObject("message_id", Long.class);
        return new AttachmentUpload(
                ChannelId.of(rs.getLong("channel_id")),
                UserId.of(rs.getLong("owner_id")),
                UploadState.valueOf(rs.getString("state")),
                attachment,
                messageId == null ? null : MessageId.of(messageId),
                instant(rs, "expires_at"),
                instant(rs, "delete_after"),
                instant(rs, "ticket_closed_at"),
                instant(rs, "created_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
