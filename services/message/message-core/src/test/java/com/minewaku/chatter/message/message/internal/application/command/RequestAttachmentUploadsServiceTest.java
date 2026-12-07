package com.minewaku.chatter.message.message.internal.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.message.api.command.RequestAttachmentUploadsUseCase;
import com.minewaku.chatter.message.message.api.command.RequestAttachmentUploadsUseCase.FileToUpload;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException.Reason;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.UploadState;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage.UploadTicket;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import com.minewaku.chatter.message.shared.port.UniqueStringIdGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

/** Research R4 step 1 and R5: the request is checked whole, and every row is written before any ticket is signed. */
class RequestAttachmentUploadsServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final Duration TICKET = Duration.ofMinutes(15);
    private static final Duration GRACE = Duration.ofMinutes(10);
    private static final ChannelId CHANNEL = ChannelId.of(200);
    private static final UserId OWNER = UserId.of(2);

    private final AttachmentStorage storage = mock(AttachmentStorage.class);
    private final AttachmentUploadRepository uploads = mock(AttachmentUploadRepository.class);
    private final ChannelMembership membership = mock(ChannelMembership.class);
    private final UniqueStringIdGenerator ids = mock(UniqueStringIdGenerator.class);
    private RequestAttachmentUploadsService service;

    @BeforeEach
    void setUp() {
        service = new RequestAttachmentUploadsService(
                storage,
                uploads,
                membership,
                new AttachmentPolicy(1000, TICKET, Duration.ofHours(6), GRACE, 64),
                ids,
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(membership.canPost(OWNER, CHANNEL)).thenReturn(true);
        when(ids.nextId()).thenReturn(
                "0193a000-0000-7000-8000-000000000001", "0193a000-0000-7000-8000-000000000002");
        when(storage.issueUpload(any(), any(), any())).thenAnswer(call -> new UploadTicket(
                "https://r2/" + call.getArgument(0).toString(), "PUT", Map.of("Content-Type", "image/png"), Map.of(),
                NOW.plus(TICKET)));
    }

    @Test
    void oneTicketPerFileInTheirOrderAfterTheRowsAreWritten() {
        RequestAttachmentUploadsUseCase.Result result =
                request(List.of(new FileToUpload("a.png", "image/png", 10), new FileToUpload("b.txt", "text/plain", 5)));

        assertThat(result.tickets()).extracting(RequestAttachmentUploadsUseCase.Ticket::attachmentId)
                .containsExactly("0193a000-0000-7000-8000-000000000001", "0193a000-0000-7000-8000-000000000002");
        assertThat(result.tickets()).allSatisfy(ticket -> {
            assertThat(ticket.method()).isEqualTo("PUT");
            assertThat(ticket.expiresAt()).isEqualTo(NOW.plus(TICKET));
        });

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<AttachmentUpload>> rows = ArgumentCaptor.forClass(List.class);
        InOrder order = inOrder(uploads, storage);
        order.verify(uploads).insertAll(rows.capture());
        order.verify(storage, org.mockito.Mockito.times(2)).issueUpload(any(), any(), eq(TICKET));
        assertThat(rows.getValue()).allSatisfy(row -> {
            assertThat(row.state()).isEqualTo(UploadState.PENDING);
            assertThat(row.channelId()).isEqualTo(CHANNEL);
            assertThat(row.ownerId()).isEqualTo(OWNER);
            assertThat(row.ticketClosedAt()).isEqualTo(NOW.plus(TICKET).plus(GRACE));
        });
        assertThat(rows.getValue().get(1).attachment().fileName()).isEqualTo("b.txt");
    }

    @Test
    void aStrangerGetsNoTicket() {
        when(membership.canPost(OWNER, CHANNEL)).thenReturn(false);

        assertThatThrownBy(() -> request(List.of(new FileToUpload("a.png", "image/png", 10))))
                .isInstanceOf(MessageAccessDeniedException.class);
        verifyNoInteractions(uploads, storage);
    }

    @Test
    void oneFileTooLargeRefusesTheWholeRequest() {
        assertThatThrownBy(() -> request(
                        List.of(new FileToUpload("a.png", "image/png", 10), new FileToUpload("b.bin", "a/b", 1001))))
                .isInstanceOfSatisfying(AttachmentUploadRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.FILE_TOO_LARGE));
        verifyNoInteractions(uploads, storage);
    }

    @Test
    void aBadFileNameRefusesTheWholeRequest() {
        assertThatThrownBy(() -> request(List.of(new FileToUpload("../a.png", "image/png", 10))))
                .isInstanceOfSatisfying(InvalidValueException.class,
                        e -> assertThat(e.rule()).isEqualTo("file_name_characters"));
        verifyNoInteractions(uploads, storage);
    }

    @Test
    void noFilesOrTooManyAreRefused() {
        assertThatThrownBy(() -> request(List.of())).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> request(Collections.nCopies(11, new FileToUpload("a.png", "image/png", 1))))
                .isInstanceOfSatisfying(AttachmentUploadRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.TOO_MANY_FILES));
        verifyNoInteractions(uploads, storage, membership);
    }

    private RequestAttachmentUploadsUseCase.Result request(List<FileToUpload> files) {
        return service.handle(new RequestAttachmentUploadsUseCase.Command(OWNER.value(), CHANNEL.value(), files));
    }
}
