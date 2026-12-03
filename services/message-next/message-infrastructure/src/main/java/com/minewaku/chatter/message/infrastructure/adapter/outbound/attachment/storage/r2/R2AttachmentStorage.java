package com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2;

import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.StoredAttachment;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2.ObjectStoreClient.PresignedPut;
import com.minewaku.chatter.message.shared.model.ChannelId;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Attachments in Cloudflare R2. The bucket is shared by every service; this one keeps its files under
 * {@code messages/{channelId}/{attachmentId}}, so a deleted channel is one prefix. Clients upload with a presigned PUT
 * that fixes the content type and length and can only create the object.
 */
@Component
public class R2AttachmentStorage implements AttachmentStorage {

    static final String ROOT = "messages/";

    private final ObjectStoreClient client;
    private final R2Properties properties;
    private final Clock clock;

    R2AttachmentStorage(ObjectStoreClient client, R2Properties properties, Clock clock) {
        this.client = client;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public UploadTicket issueUpload(StoredAttachment file, Attachment declared, Duration validFor) {
        PresignedPut put = client.presignPut(
                properties.bucket(), key(file), declared.contentType(), declared.size(), validFor);
        return new UploadTicket(put.url(), "PUT", put.signedHeaders(), Map.of(), clock.instant().plus(validFor));
    }

    @Override
    public Optional<FileHead> readHead(StoredAttachment file, int maxBytes) {
        return client.readRange(properties.bucket(), key(file), 0, Math.max(0, maxBytes - 1L))
                .map(read -> new FileHead(read.totalLength(), read.bytes()));
    }

    @Override
    public void delete(StoredAttachment file) {
        client.delete(properties.bucket(), key(file));
    }

    @Override
    public int deleteAllIn(ChannelId channelId) {
        return client.deleteByPrefix(properties.bucket(), prefix(channelId));
    }

    static String prefix(ChannelId channelId) {
        return ROOT + channelId.value() + "/";
    }

    static String key(StoredAttachment file) {
        return prefix(file.channelId()) + file.attachmentId().value();
    }
}
