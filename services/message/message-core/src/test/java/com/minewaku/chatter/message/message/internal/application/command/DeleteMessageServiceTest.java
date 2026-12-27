package com.minewaku.chatter.message.message.internal.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.message.api.command.DeleteMessageUseCase;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException.Reason;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageContent;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess.Role;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.MessageEventPublisher;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.message.internal.port.repository.ReactionRepository;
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
import org.mockito.InOrder;

/** Research R14: the author or the guild's owner deletes a message; another member does not. */
class DeleteMessageServiceTest {

    private static final ChannelId CHANNEL = ChannelId.of(200);
    private static final GuildId GUILD = GuildId.of(100);
    private static final MessageId MESSAGE = MessageId.of(5000);
    private static final UserId AUTHOR = UserId.of(2);
    private static final UserId OWNER = UserId.of(1);
    private static final UserId OTHER = UserId.of(3);

    private final MessageRepository messages = mock(MessageRepository.class);
    private final ReactionRepository reactions = mock(ReactionRepository.class);
    private final AttachmentUploadRepository uploads = mock(AttachmentUploadRepository.class);
    private final ChannelMembership membership = mock(ChannelMembership.class);
    private final MessageEventPublisher events = mock(MessageEventPublisher.class);
    private DeleteMessageService service;

    @BeforeEach
    void setUp() {
        service = new DeleteMessageService(
                messages,
                reactions,
                uploads,
                membership,
                events,
                new AttachmentPolicy(1000, Duration.ofMinutes(15), Duration.ofHours(6), Duration.ofMinutes(10), 64),
                Clock.fixed(Instant.parse("2026-12-05T10:00:00Z"), ZoneOffset.UTC));
        when(messages.find(CHANNEL, MESSAGE)).thenReturn(Optional.of(new Message(
                MESSAGE, CHANNEL, AUTHOR, MessageContent.of("hi"), null, List.of(), null)));
        when(membership.accessOf(AUTHOR, CHANNEL)).thenReturn(new ChannelAccess(GUILD, Role.MEMBER));
        when(membership.accessOf(OWNER, CHANNEL)).thenReturn(new ChannelAccess(GUILD, Role.OWNER));
        when(membership.accessOf(OTHER, CHANNEL)).thenReturn(new ChannelAccess(GUILD, Role.MEMBER));
    }

    @Test
    void theAuthorDeletes() {
        assertThat(delete(AUTHOR).deleted()).isTrue();
        InOrder order = inOrder(reactions, messages);
        order.verify(reactions).deleteFor(CHANNEL, MESSAGE);
        order.verify(messages).delete(CHANNEL, MESSAGE);
        verify(events).deleted(GUILD, CHANNEL, MESSAGE);
    }

    @Test
    void theOwnerDeletesAnotherMembersMessage() {
        assertThat(delete(OWNER).deleted()).isTrue();
        verify(messages).delete(CHANNEL, MESSAGE);
    }

    @Test
    void anotherMemberDoesNot() {
        assertThatThrownBy(() -> delete(OTHER))
                .isInstanceOfSatisfying(MessageAccessDeniedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.NOT_THE_AUTHOR));
        verify(messages, never()).delete(CHANNEL, MESSAGE);
        verifyNoInteractions(reactions);
    }

    @Test
    void aStrangerLearnsNothing() {
        when(membership.accessOf(UserId.of(9), CHANNEL)).thenReturn(ChannelAccess.NONE);

        assertThatThrownBy(() -> delete(UserId.of(9)))
                .isInstanceOfSatisfying(MessageAccessDeniedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.NOT_A_MEMBER));
        verify(messages, never()).find(CHANNEL, MESSAGE);
    }

    private DeleteMessageUseCase.Result delete(UserId caller) {
        return service.handle(new DeleteMessageUseCase.Command(caller.value(), CHANNEL.value(), MESSAGE.value()));
    }
}
