package com.minewaku.chatter.message.guild.internal.port;

import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.ImageId;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Guild icons in object storage. Core names an icon by guild and image id; the adapter alone knows the key. Failures
 * surface as {@code StorageUnavailableException}.
 */
public interface GuildIconStorage {

    /** Signs an upload of one file, fixing its type and length, that can only create the object. No network call. */
    IconUploadTicket issueUpload(GuildId guildId, ImageId imageId, String contentType, long size, Duration validFor);

    /** The first {@code maxBytes} bytes, or empty when nothing has arrived. */
    Optional<byte[]> readFirstBytes(GuildId guildId, ImageId imageId, int maxBytes);

    /** A file that is already gone counts as success. */
    void delete(GuildId guildId, ImageId imageId);

    record IconUploadTicket(
            String url, String method, Map<String, String> headers, Map<String, String> fields, Instant expiresAt) {

        public IconUploadTicket {
            Objects.requireNonNull(url, "url");
            Objects.requireNonNull(method, "method");
            Objects.requireNonNull(expiresAt, "expiresAt");
            headers = Map.copyOf(headers);
            fields = Map.copyOf(fields);
        }
    }
}
