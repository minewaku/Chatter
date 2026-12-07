package com.minewaku.chatter.message.message.internal.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.message.api.command.CompleteAttachmentUploadUseCase;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException.Reason;
import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.UploadState;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage.FileHead;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Research R4 step 3: the stored file is checked, images are judged by their bytes, a refused file is discarded. */
class CompleteAttachmentUploadServiceTest {

    private static final Instant ISSUED = Instant.parse("2026-12-07T10:00:00Z");
    private static final Instant NOW = ISSUED.plusSeconds(60);
    private static final Duration TICKET = Duration.ofMinutes(15);
    private static final Duration UPLOADED = Duration.ofHours(6);
    private static final Duration GRACE = Duration.ofMinutes(10);
    private static final ChannelId CHANNEL = ChannelId.of(200);
    private static final UserId OWNER = UserId.of(2);
    private static final AttachmentId ID = AttachmentId.of("0193a000-0000-7000-8000-000000000001");
    private static final byte[] PNG = pngHeader(640, 480);

    private final AttachmentStorage storage = mock(AttachmentStorage.class);
    private final AttachmentUploadRepository uploads = mock(AttachmentUploadRepository.class);
    private CompleteAttachmentUploadService service;

    @BeforeEach
    void setUp() {
        service = new CompleteAttachmentUploadService(
                storage,
                uploads,
                new AttachmentPolicy(1000, TICKET, UPLOADED, GRACE, 64),
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(uploads.markUploaded(any(), any(), any(), any())).thenReturn(true);
    }

    @Test
    void anImageTakesTheTypeAndSizeOfItsBytes() {
        pending("photo.jpg", "image/jpeg", 500);
        stored(800, PNG);

        CompleteAttachmentUploadUseCase.Result result = complete(ID.value().toString());

        assertThat(result).isEqualTo(new CompleteAttachmentUploadUseCase.Result(
                ID.value().toString(), "photo.jpg", "image/png", 800, 640, 480, false));
        Instant expiresAt = NOW.plus(UPLOADED);
        verify(uploads).markUploaded(
                OWNER, new Attachment(ID, "photo.jpg", "image/png", 800, 640, 480), expiresAt, expiresAt.plus(GRACE));
    }

    @Test
    void anotherFileKeepsWhatWasDeclared() {
        pending("notes.txt", "text/plain", 5);
        stored(5, "hello".getBytes(StandardCharsets.US_ASCII));

        CompleteAttachmentUploadUseCase.Result result = complete(ID.value().toString());

        assertThat(result.contentType()).isEqualTo("text/plain");
        assertThat(result.width()).isNull();
        assertThat(result.height()).isNull();
    }

    @Test
    void aFileDeclaredAsAnImageMustBeOne() {
        pending("photo.png", "image/png", 5);
        stored(5, "hello".getBytes(StandardCharsets.US_ASCII));

        assertRejected(Reason.UNREADABLE_IMAGE);
        verify(uploads).discard(ID);
        verify(uploads, never()).markUploaded(any(), any(), any(), any());
    }

    @Test
    void aStoredFileTooLargeOrEmptyIsDiscarded() {
        pending("big.bin", "application/octet-stream", 10);
        stored(1001, new byte[] {1});
        assertRejected(Reason.FILE_TOO_LARGE);

        stored(0, new byte[0]);
        assertRejected(Reason.EMPTY_FILE);
        verify(uploads, org.mockito.Mockito.times(2)).discard(ID);
    }

    @Test
    void aFileNotThereYetChangesNothing() {
        pending("photo.png", "image/png", 5);
        when(storage.readHead(any(), anyInt())).thenReturn(Optional.empty());

        assertRejected(Reason.UPLOAD_INCOMPLETE);
        verify(uploads, never()).discard(any());
    }

    @Test
    void anExpiredTicketIsRefusedWithoutReadingStorage() {
        when(uploads.find(OWNER, ID)).thenReturn(Optional.of(AttachmentUpload.issue(
                CHANNEL, OWNER, declared("a.png", "image/png", 5), NOW.minus(TICKET), TICKET, GRACE)));

        assertRejected(Reason.UPLOAD_EXPIRED);
        verifyNoInteractions(storage);
    }

    @Test
    void anUnknownOrMalformedIdIsNotFound() {
        when(uploads.find(any(), any())).thenReturn(Optional.empty());

        assertRejected(Reason.UPLOAD_NOT_FOUND);
        assertThatThrownBy(() -> complete("not-a-uuid"))
                .isInstanceOfSatisfying(AttachmentUploadRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.UPLOAD_NOT_FOUND));
    }

    @Test
    void aRefusedOrReleasedRowIsNotFound() {
        Attachment attachment = declared("a.png", "image/png", 5);
        when(uploads.find(OWNER, ID)).thenReturn(Optional.of(new AttachmentUpload(
                CHANNEL, OWNER, UploadState.DISCARDED, attachment, null, null, NOW, NOW, ISSUED)));

        assertRejected(Reason.UPLOAD_NOT_FOUND);
        verifyNoInteractions(storage);
    }

    @Test
    void completingTwiceGivesTheFirstResult() {
        Attachment verified = new Attachment(ID, "a.png", "image/png", 800, 640, 480);
        when(uploads.find(OWNER, ID)).thenReturn(Optional.of(new AttachmentUpload(
                CHANNEL, OWNER, UploadState.CLAIMED, verified, MessageId.of(1), null, NOW, NOW, ISSUED)));

        CompleteAttachmentUploadUseCase.Result result = complete(ID.value().toString());

        assertThat(result.alreadyCompleted()).isTrue();
        assertThat(result.width()).isEqualTo(640);
        verifyNoInteractions(storage);
    }

    @Test
    void aCompletionThatLostTheRaceReturnsTheWinnersResult() {
        AttachmentUpload pending = AttachmentUpload.issue(
                CHANNEL, OWNER, declared("a.png", "image/png", 5), ISSUED, TICKET, GRACE);
        Attachment verified = new Attachment(ID, "a.png", "image/png", 800, 640, 480);
        AttachmentUpload winner = new AttachmentUpload(
                CHANNEL, OWNER, UploadState.UPLOADED, verified, null, NOW.plus(UPLOADED), NOW.plus(UPLOADED), NOW, ISSUED);
        when(uploads.find(OWNER, ID)).thenReturn(Optional.of(pending), Optional.of(winner));
        stored(800, PNG);
        when(uploads.markUploaded(any(), any(), any(), any())).thenReturn(false);

        assertThat(complete(ID.value().toString()).alreadyCompleted()).isTrue();
    }

    @Test
    void onlyTheConfiguredFirstBytesAreRead() {
        pending("a.png", "image/png", 5);
        stored(800, PNG);

        complete(ID.value().toString());

        ArgumentCaptor<Integer> bytes = ArgumentCaptor.forClass(Integer.class);
        verify(storage).readHead(any(), bytes.capture());
        assertThat(bytes.getValue()).isEqualTo(64);
    }

    private void pending(String name, String type, long size) {
        when(uploads.find(OWNER, ID)).thenReturn(Optional.of(
                AttachmentUpload.issue(CHANNEL, OWNER, declared(name, type, size), ISSUED, TICKET, GRACE)));
    }

    private void stored(long size, byte[] head) {
        when(storage.readHead(any(), anyInt())).thenReturn(Optional.of(new FileHead(size, head)));
    }

    private static Attachment declared(String name, String type, long size) {
        return new Attachment(ID, name, type, size, null, null);
    }

    private void assertRejected(Reason reason) {
        assertThatThrownBy(() -> complete(ID.value().toString()))
                .isInstanceOfSatisfying(AttachmentUploadRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(reason));
    }

    private CompleteAttachmentUploadUseCase.Result complete(String id) {
        return service.handle(new CompleteAttachmentUploadUseCase.Command(OWNER.value(), id));
    }

    private static byte[] pngHeader(int width, int height) {
        byte[] b = new byte[24];
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 'I', 'H', 'D', 'R'};
        System.arraycopy(signature, 0, b, 0, signature.length);
        b[18] = (byte) (width >> 8);
        b[19] = (byte) width;
        b[22] = (byte) (height >> 8);
        b[23] = (byte) height;
        return b;
    }
}
