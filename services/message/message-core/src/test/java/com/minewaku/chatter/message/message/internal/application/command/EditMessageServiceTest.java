package com.minewaku.chatter.message.message.internal.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.message.api.command.EditMessageUseCase;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException.Reason;
import com.minewaku.chatter.message.message.api.exception.MessageNotFoundException;
import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageContent;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.UploadState;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess.Role;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.MessageEventPublisher;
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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

/** Research R12: only the author edits; an edit can drop files, released before the message is rewritten. */
class EditMessageServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final Duration GRACE = Duration.ofMinutes(10);
    private static final ChannelId CHANNEL = ChannelId.of(200);
    private static final GuildId GUILD = GuildId.of(100);
    private static final MessageId MESSAGE = MessageId.of(5000);
    private static final UserId AUTHOR = UserId.of(2);
    private static final UserId OWNER = UserId.of(1);
    private static final Attachment FIRST =
            new Attachment(AttachmentId.of("0193a000-0000-7000-8000-000000000001"), "a.png", "image/png", 10, 4, 3);
    private static final Attachment SECOND =
            new Attachment(AttachmentId.of("0193a000-0000-7000-8000-000000000002"), "b.txt", "text/plain", 5, null, null);
    private static final Message ORIGINAL =
            new Message(MESSAGE, CHANNEL, AUTHOR, MessageContent.of("hi"), null, List.of(FIRST, SECOND), null);

    private final MessageRepository messages = mock(MessageRepository.class);
    private final AttachmentUploadRepository uploads = mock(AttachmentUploadRepository.class);
    private final ChannelMembership membership = mock(ChannelMembership.class);
    private final MessageEventPublisher events = mock(MessageEventPublisher.class);
    private EditMessageService service;

    @BeforeEach
    void setUp() {
        service = new EditMessageService(
                messages,
                uploads,
                membership,
                events,
                new AttachmentPolicy(1000, Duration.ofMinutes(15), Duration.ofHours(6), GRACE, 64),
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(messages.find(CHANNEL, MESSAGE)).thenReturn(Optional.of(ORIGINAL));
        when(membership.accessOf(AUTHOR, CHANNEL)).thenReturn(new ChannelAccess(GUILD, Role.MEMBER));
        when(membership.accessOf(OWNER, CHANNEL)).thenReturn(new ChannelAccess(GUILD, Role.OWNER));
    }

    @Test
    void theAuthorChangesTheText() {
        assertThat(edit(AUTHOR, "hello", null).changed()).isTrue();

        Message edited = written();
        assertThat(edited.content().value()).isEqualTo("hello");
        assertThat(edited.editedAt()).isEqualTo(NOW);
        assertThat(edited.attachments()).containsExactly(FIRST, SECOND);
        verify(events).edited(GUILD, edited);
        verifyNoInteractions(uploads);
    }

    @Test
    void evenTheOwnerCannotEditAnothersMessage() {
        assertThatThrownBy(() -> edit(OWNER, "hello", null))
                .isInstanceOfSatisfying(MessageAccessDeniedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.NOT_THE_AUTHOR));
        verify(messages, never()).save(any());
    }

    @Test
    void aStrangerLearnsNothing() {
        when(membership.accessOf(UserId.of(9), CHANNEL)).thenReturn(ChannelAccess.NONE);

        assertThatThrownBy(() -> edit(UserId.of(9), "hello", null))
                .isInstanceOfSatisfying(MessageAccessDeniedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.NOT_A_MEMBER));
        verify(messages, never()).find(any(), any());
    }

    @Test
    void aMissingMessageIsNotFound() {
        when(messages.find(CHANNEL, MESSAGE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> edit(AUTHOR, "hello", null)).isInstanceOf(MessageNotFoundException.class);
    }

    @Test
    void askingForWhatItAlreadyIsChangesNothing() {
        assertThat(edit(AUTHOR, "hi", List.of(id(FIRST), id(SECOND))).changed()).isFalse();

        verify(messages, never()).save(any());
        verifyNoInteractions(events, uploads);
    }

    @Test
    void aDroppedFileIsReleasedBeforeTheMessageIsRewritten() {
        assertThat(edit(AUTHOR, null, List.of(id(SECOND))).changed()).isTrue();

        AttachmentUpload releasing =
                AttachmentUpload.releasing(CHANNEL, AUTHOR, FIRST, MESSAGE, NOW, GRACE);
        InOrder order = inOrder(uploads, messages);
        order.verify(uploads).release(List.of(releasing));
        order.verify(messages).save(any());
        assertThat(releasing.state()).isEqualTo(UploadState.RELEASING);
        assertThat(written().attachments()).containsExactly(SECOND);
        assertThat(written().content().value()).isEqualTo("hi");
    }

    @Test
    void aKeptIdTheMessageDoesNotHoldIsRefused() {
        assertThatThrownBy(() -> edit(AUTHOR, null, List.of("0193a000-0000-7000-8000-000000000009")))
                .isInstanceOfSatisfying(InvalidValueException.class,
                        e -> assertThat(e.rule()).isEqualTo("attachment_not_in_message"));
        assertThatThrownBy(() -> edit(AUTHOR, null, List.of(id(FIRST), id(FIRST))))
                .isInstanceOf(InvalidValueException.class);
        verify(messages, never()).save(any());
    }

    @Test
    void droppingTheLastFileOfAMessageWithoutTextIsRefused() {
        Message onlyFile = new Message(MESSAGE, CHANNEL, AUTHOR, MessageContent.of(""), null, List.of(FIRST), null);
        when(messages.find(CHANNEL, MESSAGE)).thenReturn(Optional.of(onlyFile));

        assertThatThrownBy(() -> edit(AUTHOR, null, List.of()))
                .isInstanceOfSatisfying(InvalidValueException.class,
                        e -> assertThat(e.rule()).isEqualTo("message_empty"));
        verifyNoInteractions(uploads);
    }

    @Test
    void announcingIsBestEffort() {
        doThrow(new IllegalStateException("kafka")).when(events).edited(any(), any());

        assertThat(edit(AUTHOR, "hello", null).changed()).isTrue();
    }

    private static String id(Attachment attachment) {
        return attachment.id().value().toString();
    }

    private Message written() {
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(messages).save(captor.capture());
        return captor.getValue();
    }

    private EditMessageUseCase.Result edit(UserId caller, String content, List<String> kept) {
        return service.handle(
                new EditMessageUseCase.Command(caller.value(), CHANNEL.value(), MESSAGE.value(), content, kept));
    }
}
