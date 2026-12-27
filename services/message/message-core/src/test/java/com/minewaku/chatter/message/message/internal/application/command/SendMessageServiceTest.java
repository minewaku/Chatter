package com.minewaku.chatter.message.message.internal.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.message.api.command.SendMessageUseCase;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException.Reason;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.SendNonce;
import com.minewaku.chatter.message.message.internal.model.UploadState;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess.Role;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.MessageEventPublisher;
import com.minewaku.chatter.message.message.internal.port.MessageIdGenerator;
import com.minewaku.chatter.message.message.internal.port.SendDeduplication;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** Research R3, R5 and R7: validate, reserve the nonce, claim all or nothing, write once, then tidy up. */
class SendMessageServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final Duration GRACE = Duration.ofMinutes(10);
    private static final ChannelId CHANNEL = ChannelId.of(200);
    private static final GuildId GUILD = GuildId.of(100);
    private static final UserId AUTHOR = UserId.of(2);
    private static final MessageId NEXT = MessageId.of(5000);
    private static final AttachmentId FIRST = AttachmentId.of("0193a000-0000-7000-8000-000000000001");
    private static final AttachmentId SECOND = AttachmentId.of("0193a000-0000-7000-8000-000000000002");

    private final MessageRepository messages = mock(MessageRepository.class);
    private final AttachmentUploadRepository uploads = mock(AttachmentUploadRepository.class);
    private final ChannelMembership membership = mock(ChannelMembership.class);
    private final SendDeduplication deduplication = mock(SendDeduplication.class);
    private final MessageIdGenerator messageIds = mock(MessageIdGenerator.class);
    private final MessageEventPublisher events = mock(MessageEventPublisher.class);
    private final TransactionTemplate transaction = mock(TransactionTemplate.class);
    private SendMessageService service;

    @BeforeEach
    void setUp() {
        service = new SendMessageService(
                messages,
                uploads,
                membership,
                deduplication,
                messageIds,
                events,
                new AttachmentPolicy(1000, Duration.ofMinutes(15), Duration.ofHours(6), GRACE, 64),
                Clock.fixed(NOW, ZoneOffset.UTC),
                transaction);
        when(transaction.execute(any()))
                .thenAnswer(call -> call.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        when(membership.accessOf(AUTHOR, CHANNEL)).thenReturn(new ChannelAccess(GUILD, Role.MEMBER));
        when(messageIds.next()).thenReturn(NEXT);
        when(deduplication.reserve(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(messages.find(any(), any())).thenReturn(Optional.empty());
    }

    @Test
    void aTextMessageIsWrittenAndAnnounced() {
        SendMessageUseCase.Result result = send("hello", null, null);

        assertThat(result).isEqualTo(new SendMessageUseCase.Result(NEXT.value(), false));
        Message written = written();
        assertThat(written.content().value()).isEqualTo("hello");
        assertThat(written.authorId()).isEqualTo(AUTHOR);
        assertThat(written.attachments()).isEmpty();
        verify(events).created(GUILD, written, null);
        verifyNoInteractions(uploads, deduplication);
    }

    @Test
    void aStrangerCannotSend() {
        when(membership.accessOf(AUTHOR, CHANNEL)).thenReturn(ChannelAccess.NONE);

        assertThatThrownBy(() -> send("hello", null, null))
                .isInstanceOfSatisfying(MessageAccessDeniedException.class,
                        e -> assertThat(e.reason()).isEqualTo(MessageAccessDeniedException.Reason.NOT_A_MEMBER));
        verify(messages, never()).save(any());
    }

    @Test
    void attachmentsNeedANonce() {
        assertThatThrownBy(() -> send("", List.of(FIRST.value().toString()), null))
                .isInstanceOfSatisfying(InvalidValueException.class,
                        e -> assertThat(e.rule()).isEqualTo("nonce_required"));
        verifyNoInteractions(membership, uploads);
    }

    @Test
    void anEmptyMessageIsRefused() {
        assertThatThrownBy(() -> send("   ", List.of(), "n1"))
                .isInstanceOfSatisfying(InvalidValueException.class,
                        e -> assertThat(e.rule()).isEqualTo("message_empty"));
    }

    @Test
    void anAttachmentNamedTwiceIsRefused() {
        String id = FIRST.value().toString();

        assertThatThrownBy(() -> send("", List.of(id, id), "n1"))
                .isInstanceOfSatisfying(InvalidValueException.class,
                        e -> assertThat(e.rule()).isEqualTo("duplicate_attachment"));
    }

    @Test
    void moreThanTenAttachmentsAreRefused() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i <= Message.MAX_ATTACHMENTS; i++) {
            ids.add(UUID.randomUUID().toString());
        }

        assertThatThrownBy(() -> send("", ids, "n1")).isInstanceOfSatisfying(
                AttachmentUploadRejectedException.class, e -> assertThat(e.reason()).isEqualTo(Reason.TOO_MANY_FILES));
    }

    @Test
    void anAttachmentIdThatIsNotOneIsNotUsable() {
        assertThatThrownBy(() -> send("", List.of("../../etc/passwd"), "n1"))
                .isInstanceOfSatisfying(AttachmentUploadRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.ATTACHMENT_NOT_USABLE));
    }

    @Test
    void attachmentsAreClaimedInTheClientsOrderAndTheirRowsRemovedAfterTheWrite() {
        claimable(SECOND, FIRST); // the ledger answers in its own order

        send("look", List.of(FIRST.value().toString(), SECOND.value().toString()), "n1");

        Message written = written();
        assertThat(written.attachments()).extracting(Attachment::id).containsExactly(FIRST, SECOND);
        InOrder order = inOrder(uploads, messages, events);
        order.verify(uploads).claim(AUTHOR, CHANNEL, Set.of(FIRST, SECOND), NEXT, NOW, NOW.plus(GRACE));
        order.verify(messages).save(written);
        order.verify(uploads).deleteClaimed(NEXT, Set.of(FIRST, SECOND), NOW);
        order.verify(events).created(GUILD, written, SendNonce.of("n1"));
    }

    @Test
    void aClaimThatMissesOneFileWritesNothing() {
        claimable(FIRST);

        assertThatThrownBy(() -> send("", List.of(FIRST.value().toString(), SECOND.value().toString()), "n1"))
                .isInstanceOfSatisfying(AttachmentUploadRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.ATTACHMENT_NOT_USABLE));
        verify(messages, never()).save(any());
        verify(uploads, never()).deleteClaimed(any(), anySet(), any());
        verifyNoInteractions(events);
    }

    @Test
    void aRetryOfAWrittenMessageReturnsItUnchanged() {
        MessageId first = MessageId.of(4000);
        when(deduplication.reserve(CHANNEL, AUTHOR, SendNonce.of("n1"), NEXT)).thenReturn(Optional.of(first));
        when(messages.find(CHANNEL, first)).thenReturn(Optional.of(mock(Message.class)));

        assertThat(send("hello", null, "n1")).isEqualTo(new SendMessageUseCase.Result(first.value(), true));
        verify(messages, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    void aRetryOfAnUnfinishedSendFinishesItWithTheFirstId() {
        MessageId first = MessageId.of(4000);
        when(deduplication.reserve(CHANNEL, AUTHOR, SendNonce.of("n1"), NEXT)).thenReturn(Optional.of(first));
        when(uploads.claim(any(), any(), anySet(), eq(first), any(), any()))
                .thenReturn(List.of(uploaded(FIRST, first)));

        SendMessageUseCase.Result result = send("", List.of(FIRST.value().toString()), "n1");

        assertThat(result).isEqualTo(new SendMessageUseCase.Result(first.value(), false));
        assertThat(written().id()).isEqualTo(first);
    }

    @Test
    void tidyingUpAndAnnouncingAreBestEffort() {
        claimable(FIRST);
        doThrow(new IllegalStateException("db")).when(uploads).deleteClaimed(any(), anySet(), any());
        doThrow(new IllegalStateException("kafka")).when(events).created(any(), any(), any());

        assertThat(send("", List.of(FIRST.value().toString()), "n1").messageId()).isEqualTo(NEXT.value());
        verify(messages).save(any());
    }

    private void claimable(AttachmentId... ids) {
        List<AttachmentUpload> rows = new ArrayList<>();
        for (AttachmentId id : ids) {
            rows.add(uploaded(id, NEXT));
        }
        when(uploads.claim(any(), any(), anySet(), eq(NEXT), any(), any())).thenReturn(Collections.unmodifiableList(rows));
    }

    private static AttachmentUpload uploaded(AttachmentId id, MessageId messageId) {
        Attachment attachment = new Attachment(id, "cat.png", "image/png", 10, 4, 3);
        return new AttachmentUpload(
                CHANNEL, AUTHOR, UploadState.CLAIMED, attachment, messageId, null, NOW.plus(GRACE), NOW, NOW);
    }

    private Message written() {
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(messages).save(captor.capture());
        return captor.getValue();
    }

    private SendMessageUseCase.Result send(String content, List<String> attachmentIds, String nonce) {
        return service.handle(new SendMessageUseCase.Command(
                AUTHOR.value(), CHANNEL.value(), content, null, attachmentIds, nonce));
    }
}
