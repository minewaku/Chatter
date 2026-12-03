package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.StoredAttachment;
import com.minewaku.chatter.message.shared.model.ChannelId;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The object storage, seen from core. No method exposes a bucket, a key or a provider type: core names a file by
 * channel and attachment id and the adapter alone knows where it lives. Provider failures surface as
 * {@code AttachmentStorageUnavailableException}.
 */
public interface AttachmentStorage {

    /**
     * Signs an upload of one file to the location of exactly this attachment. The client sends it straight to the
     * provider. The declared type and size are bound into the signature wherever the provider can enforce them. Makes
     * no change in storage.
     */
    UploadTicket issueUpload(StoredAttachment file, Attachment declared, Duration validFor);

    /**
     * The stored file's size and its first {@code maxBytes} bytes (all of it when shorter). Empty when nothing has
     * arrived: this is also how completion learns that the upload is still missing.
     */
    Optional<FileHead> readHead(StoredAttachment file, int maxBytes);

    /** Deletes the stored file. A file that is already gone counts as success. */
    void delete(StoredAttachment file);

    /** Deletes every stored file of a channel. Safe to repeat. Returns how many files were deleted. */
    int deleteAllIn(ChannelId channelId);

    /** What a client needs to upload one file. */
    record UploadTicket(
            String url, String method, Map<String, String> headers, Map<String, String> fields, Instant expiresAt) {

        public UploadTicket {
            Objects.requireNonNull(url, "url");
            Objects.requireNonNull(method, "method");
            Objects.requireNonNull(expiresAt, "expiresAt");
            headers = Map.copyOf(headers);
            fields = Map.copyOf(fields);
        }
    }

    /** {@code size} is the whole stored length; {@code firstBytes} at most what was asked for. */
    record FileHead(long size, byte[] firstBytes) {

        public FileHead {
            Objects.requireNonNull(firstBytes, "firstBytes");
        }
    }
}
