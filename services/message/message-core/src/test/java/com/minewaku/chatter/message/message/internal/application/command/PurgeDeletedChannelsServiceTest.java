package com.minewaku.chatter.message.message.internal.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.message.api.command.PurgeDeletedChannelsUseCase;
import com.minewaku.chatter.message.message.internal.model.ChannelPurge;
import com.minewaku.chatter.message.message.internal.port.AttachmentStorage;
import com.minewaku.chatter.message.message.internal.port.repository.AttachmentUploadRepository;
import com.minewaku.chatter.message.message.internal.port.repository.ChannelPurgeRepository;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.message.internal.port.repository.ReactionRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

class PurgeDeletedChannelsServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    private static final ChannelId CHANNEL = ChannelId.of(42);
    private static final ChannelPurge DUE = new ChannelPurge(CHANNEL, NOW.minus(Duration.ofDays(30)), NOW);

    private final ChannelPurgeRepository purges = mock(ChannelPurgeRepository.class);
    private final AttachmentStorage storage = mock(AttachmentStorage.class);
    private final AttachmentUploadRepository uploads = mock(AttachmentUploadRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final ReactionRepository reactions = mock(ReactionRepository.class);
    private final TransactionTemplate transaction = mock(TransactionTemplate.class);
    private PurgeDeletedChannelsService service;

    @BeforeEach
    void setUp() {
        when(transaction.execute(any())).thenAnswer(call -> call.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        when(purges.lockNextDue(NOW)).thenReturn(Optional.of(DUE), Optional.empty());
        service = new PurgeDeletedChannelsService(
                purges,
                storage,
                uploads,
                messages,
                reactions,
                new SweepPolicy(10, Duration.ofMinutes(5)),
                Clock.fixed(NOW, ZoneOffset.UTC),
                transaction);
    }

    @Test
    void waitsWhileATicketOfTheChannelCanStillDeliverAFile() {
        Instant ticketClose = NOW.plus(Duration.ofMinutes(12));
        when(uploads.latestTicketClose(CHANNEL)).thenReturn(Optional.of(ticketClose));

        PurgeDeletedChannelsUseCase.Result result = service.handle(new PurgeDeletedChannelsUseCase.Command());

        verify(purges).postpone(CHANNEL, ticketClose);
        verify(storage, never()).deleteAllIn(any());
        verify(uploads, never()).deleteAllIn(any());
        verify(reactions, never()).deleteAllIn(any(), any(), any());
        assertThat(result.purged()).isZero();
        assertThat(result.failed()).isZero();
    }

    @Test
    void purgesOnceEveryTicketIsClosed() {
        when(uploads.latestTicketClose(CHANNEL)).thenReturn(Optional.of(NOW));

        PurgeDeletedChannelsUseCase.Result result = service.handle(new PurgeDeletedChannelsUseCase.Command());

        verify(storage).deleteAllIn(CHANNEL);
        verify(uploads).deleteAllIn(CHANNEL);
        InOrder order = inOrder(reactions, messages, purges);
        order.verify(reactions).deleteAllIn(CHANNEL, DUE.channelCreatedAt(), NOW);
        order.verify(messages).deleteAllIn(CHANNEL, DUE.channelCreatedAt(), NOW);
        order.verify(purges).delete(CHANNEL);
        assertThat(result.purged()).isEqualTo(1);
    }
}
