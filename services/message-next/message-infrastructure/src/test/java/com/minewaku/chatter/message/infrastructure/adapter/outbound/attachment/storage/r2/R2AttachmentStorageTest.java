package com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2.ObjectStoreClient.PresignedPut;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2.ObjectStoreClient.RangeRead;
import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.StoredAttachment;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage.FileHead;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage.UploadTicket;
import com.minewaku.chatter.message.shared.model.ChannelId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Research R4 and R13: keys {@code messages/{channelId}/{attachmentId}}, and what core gets back from the client. */
class R2AttachmentStorageTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final ChannelId CHANNEL = ChannelId.of(200);
    private static final AttachmentId ID = AttachmentId.of("0193a000-0000-7000-8000-000000000001");
    private static final StoredAttachment FILE = new StoredAttachment(CHANNEL, ID);
    private static final String KEY = "messages/200/0193a000-0000-7000-8000-000000000001";

    private final ObjectStoreClient client = mock(ObjectStoreClient.class);
    private final R2AttachmentStorage storage = new R2AttachmentStorage(
            client,
            new R2Properties("account", null, null, "bucket", "key", "secret", null, null),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void aTicketIsAPresignedPutOfTheDeclaredTypeAndLength() {
        when(client.presignPut("bucket", KEY, "image/png", 10, Duration.ofMinutes(15)))
                .thenReturn(new PresignedPut("https://r2/put", Map.of("If-None-Match", "*")));

        UploadTicket ticket = storage.issueUpload(
                FILE, new Attachment(ID, "a.png", "image/png", 10, null, null), Duration.ofMinutes(15));

        assertThat(ticket.url()).isEqualTo("https://r2/put");
        assertThat(ticket.method()).isEqualTo("PUT");
        assertThat(ticket.headers()).containsEntry("If-None-Match", "*");
        assertThat(ticket.fields()).isEmpty();
        assertThat(ticket.expiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
    }

    @Test
    void theHeadIsTheFirstBytesAndTheWholeLength() {
        when(client.readRange("bucket", KEY, 0, 63)).thenReturn(Optional.of(new RangeRead(new byte[] {1, 2}, 800)));

        FileHead head = storage.readHead(FILE, 64).orElseThrow();

        assertThat(head.size()).isEqualTo(800);
        assertThat(head.firstBytes()).containsExactly(1, 2);
    }

    @Test
    void aMissingFileHasNoHead() {
        when(client.readRange("bucket", KEY, 0, 63)).thenReturn(Optional.empty());

        assertThat(storage.readHead(FILE, 64)).isEmpty();
    }

    @Test
    void deletesAreByKeyAndByChannelPrefix() {
        when(client.deleteByPrefix("bucket", "messages/200/")).thenReturn(3);

        storage.delete(FILE);
        assertThat(storage.deleteAllIn(CHANNEL)).isEqualTo(3);

        verify(client).delete("bucket", KEY);
    }
}
