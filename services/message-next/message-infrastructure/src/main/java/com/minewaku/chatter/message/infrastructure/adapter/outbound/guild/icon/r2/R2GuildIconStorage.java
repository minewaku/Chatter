package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.icon.r2;

import com.minewaku.chatter.message.guild.internal.port.GuildIconStorage;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2.ObjectStoreClient;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2.ObjectStoreClient.PresignedPut;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2.R2Properties;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.ImageId;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Guild icons in the shared R2 bucket, at {@code guilds/{guildId}/icon/{imageId}}, through the same client as
 * attachments. A presigned PUT fixes type and length and can only create the object.
 */
@Component
public class R2GuildIconStorage implements GuildIconStorage {

    private final ObjectStoreClient client;
    private final R2Properties properties;
    private final Clock clock;

    R2GuildIconStorage(ObjectStoreClient client, R2Properties properties, Clock clock) {
        this.client = client;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public IconUploadTicket issueUpload(
            GuildId guildId, ImageId imageId, String contentType, long size, Duration validFor) {
        PresignedPut put = client.presignPut(properties.bucket(), key(guildId, imageId), contentType, size, validFor);
        return new IconUploadTicket(put.url(), "PUT", put.signedHeaders(), Map.of(), clock.instant().plus(validFor));
    }

    @Override
    public Optional<byte[]> readFirstBytes(GuildId guildId, ImageId imageId, int maxBytes) {
        return client.readRange(properties.bucket(), key(guildId, imageId), 0, Math.max(0, maxBytes - 1L))
                .map(ObjectStoreClient.RangeRead::bytes);
    }

    @Override
    public void delete(GuildId guildId, ImageId imageId) {
        client.delete(properties.bucket(), key(guildId, imageId));
    }

    static String key(GuildId guildId, ImageId imageId) {
        return "guilds/" + guildId.value() + "/icon/" + imageId.value();
    }
}
