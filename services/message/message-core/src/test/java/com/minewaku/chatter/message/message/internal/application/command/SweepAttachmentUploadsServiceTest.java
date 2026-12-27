package com.minewaku.chatter.message.message.internal.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.message.api.command.SweepAttachmentUploadsUseCase;
import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageContent;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.StoredAttachment;
import com.minewaku.chatter.message.message.internal.model.UploadState;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.shared.exception.StorageUnavailableException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** Research R5, the sweeper table: a file is deleted only when nothing will use it, never without asking the message. */
class SweepAttachmentUploadsServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final Duration RETRY = Duration.ofMinutes(5);
    private static final ChannelId CHANNEL = ChannelId.of(200);
    private static final UserId OWNER = UserId.of(2);
    private static final MessageId MESSAGE = MessageId.of(5000);
    private static final Attachment FILE =
            new Attachment(AttachmentId.of("0193a000-0000-7000-8000-000000000001"), "a.png", "image/png", 10, 4, 3);
    private static final StoredAttachment LOCATION = new StoredAttachment(CHANNEL, FILE.id());

    private final AttachmentStorage storage = mock(AttachmentStorage.class);
    private final AttachmentUploadRepository uploads = mock(AttachmentUploadRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final TransactionTemplate transaction = mock(TransactionTemplate.class);
    private SweepAttachmentUploadsService service;

    @BeforeEach
    void setUp() {
        service = new SweepAttachmentUploadsService(
                storage, uploads, messages, new SweepPolicy(3, RETRY), Clock.fixed(NOW, ZoneOffset.UTC), transaction);
        when(transaction.execute(any()))
                .thenAnswer(call -> call.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
    }

    @Test
    void anAbandonedUploadIsDeletedFileFirst() {
        due(row(UploadState.PENDING, null, NOW.minusSeconds(1)));

        assertThat(sweep()).isEqualTo(new SweepAttachmentUploadsUseCase.Result(1, 0, 0));
        InOrder order = inOrder(storage, uploads);
        order.verify(storage).delete(LOCATION);
        order.verify(uploads).delete(FILE.id());
        verifyNoInteractions(messages);
    }

    @Test
    void uploadedAndDiscardedFilesAreDeletedToo() {
        due(row(UploadState.UPLOADED, null, NOW.minusSeconds(1)), row(UploadState.DISCARDED, null, null));

        assertThat(sweep()).isEqualTo(new SweepAttachmentUploadsUseCase.Result(2, 0, 0));
        verify(storage, times(2)).delete(LOCATION);
    }

    @Test
    void aClaimedFileItsMessageHoldsIsKept() {
        due(row(UploadState.CLAIMED, MESSAGE, null));
        when(messages.find(CHANNEL, MESSAGE)).thenReturn(Optional.of(holding(FILE)));

        assertThat(sweep()).isEqualTo(new SweepAttachmentUploadsUseCase.Result(0, 1, 0));
        verify(storage, never()).delete(any());
        verify(uploads).delete(FILE.id());
    }

    @Test
    void aClaimForAMessageNeverWrittenDeletesTheFile() {
        due(row(UploadState.CLAIMED, MESSAGE, null));
        when(messages.find(CHANNEL, MESSAGE)).thenReturn(Optional.empty());

        assertThat(sweep()).isEqualTo(new SweepAttachmentUploadsUseCase.Result(1, 0, 0));
        verify(storage).delete(LOCATION);
    }

    @Test
    void aReleaseThatDidNotHappenKeepsTheFile() {
        due(row(UploadState.RELEASING, MESSAGE, null));
        when(messages.find(CHANNEL, MESSAGE)).thenReturn(Optional.of(holding(FILE)));

        assertThat(sweep().kept()).isEqualTo(1);
        verify(storage, never()).delete(any());
    }

    @Test
    void aReleasedFileTheMessageNoLongerHoldsIsDeleted() {
        due(row(UploadState.RELEASING, MESSAGE, null));
        Attachment other = new Attachment(
                AttachmentId.of("0193a000-0000-7000-8000-000000000002"), "b.png", "image/png", 10, 4, 3);
        when(messages.find(CHANNEL, MESSAGE)).thenReturn(Optional.of(holding(other)));

        assertThat(sweep().deleted()).isEqualTo(1);
        verify(storage).delete(LOCATION);
    }

    @Test
    void aFailureKeepsTheRowForLater() {
        due(row(UploadState.PENDING, null, NOW.minusSeconds(1)));
        doThrow(new StorageUnavailableException("down")).when(storage).delete(any());

        assertThat(sweep()).isEqualTo(new SweepAttachmentUploadsUseCase.Result(0, 0, 1));
        verify(uploads).postpone(FILE.id(), NOW.plus(RETRY));
        verify(uploads, never()).delete(any());
    }

    @Test
    void oneRunHandlesAtMostTheBatch() {
        AttachmentUpload row = row(UploadState.DISCARDED, null, null);
        when(uploads.lockNextDue(NOW)).thenReturn(Optional.of(row));

        assertThat(sweep().deleted()).isEqualTo(3);
        verify(uploads, times(3)).lockNextDue(NOW);
    }

    private void due(AttachmentUpload... rows) {
        List<Optional<AttachmentUpload>> answers = new ArrayList<>();
        for (AttachmentUpload row : rows) {
            answers.add(Optional.of(row));
        }
        answers.add(Optional.empty());
        when(uploads.lockNextDue(NOW))
                .thenReturn(answers.get(0), answers.subList(1, answers.size()).toArray(Optional[]::new));
    }

    private static AttachmentUpload row(UploadState state, MessageId messageId, Instant expiresAt) {
        Instant closed = NOW.minus(Duration.ofMinutes(1));
        return new AttachmentUpload(
                CHANNEL, OWNER, state, FILE, messageId, expiresAt, closed, closed, NOW.minus(Duration.ofHours(1)));
    }

    private static Message holding(Attachment attachment) {
        return new Message(MESSAGE, CHANNEL, OWNER, MessageContent.of(""), null, List.of(attachment), null);
    }

    private SweepAttachmentUploadsUseCase.Result sweep() {
        return service.handle(new SweepAttachmentUploadsUseCase.Command());
    }
}
