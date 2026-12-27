package com.minewaku.chatter.message.message.internal.application.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.query.ReadHistoryUseCase.MessageView;
import com.minewaku.chatter.message.message.api.query.ReadHistoryUseCase.Query;
import com.minewaku.chatter.message.message.api.query.ReadHistoryUseCase.ReactionView;
import com.minewaku.chatter.message.message.internal.model.Emoji;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageContent;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.ReactionSummary;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.MessageIdGenerator;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.message.internal.port.repository.ReactionRepository;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReadHistoryServiceTest {

    private static final ChannelId CHANNEL = ChannelId.of(42);
    private static final UserId READER = UserId.of(7);

    private final MessageRepository messages = mock(MessageRepository.class);
    private final ChannelMembership membership = mock(ChannelMembership.class);
    private final MessageIdGenerator ids = mock(MessageIdGenerator.class);
    private final ReactionRepository reactions = mock(ReactionRepository.class);
    private ReadHistoryService service;

    @BeforeEach
    void setUp() {
        when(membership.canPost(READER, CHANNEL)).thenReturn(true);
        when(ids.timeOf(any())).thenReturn(Instant.EPOCH);
        service = new ReadHistoryService(messages, membership, ids, reactions);
    }

    @Test
    void aroundPutsNewerThenTheAnchorThenOlder() {
        MessageId anchor = MessageId.of(100);
        when(messages.readAfter(CHANNEL, anchor, 2)).thenReturn(messages(102, 101));
        when(messages.find(CHANNEL, anchor)).thenReturn(Optional.of(message(100)));
        when(messages.readBefore(CHANNEL, anchor, 2)).thenReturn(messages(99, 98));

        assertThat(read(null, null, 100L, 5)).containsExactly(102L, 101L, 100L, 99L, 98L);
    }

    @Test
    void aroundFillsWithOlderWhenFewAreNewerOrTheAnchorIsGone() {
        MessageId anchor = MessageId.of(100);
        when(messages.readAfter(CHANNEL, anchor, 2)).thenReturn(messages(101));
        when(messages.find(CHANNEL, anchor)).thenReturn(Optional.empty());
        when(messages.readBefore(CHANNEL, anchor, 4)).thenReturn(messages(99, 98, 97, 96));

        assertThat(read(null, null, 100L, 5)).containsExactly(101L, 99L, 98L, 97L, 96L);
    }

    @Test
    void noAnchorReadsTheNewestWithTheDefaultLimit() {
        when(messages.readBefore(CHANNEL, null, 50)).thenReturn(messages(3, 2, 1));

        assertThat(read(null, null, null, null)).containsExactly(3L, 2L, 1L);
    }

    @Test
    void moreThanOneAnchorIsRefused() {
        assertThatThrownBy(() -> read(5L, 1L, null, null)).isInstanceOf(InvalidValueException.class);
        verifyNoInteractions(messages);
    }

    @Test
    void aLimitOutsideOneToAHundredIsRefused() {
        assertThatThrownBy(() -> read(null, null, null, 0)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> read(null, null, null, 101)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void aStrangerReadsNothing() {
        when(membership.canPost(READER, CHANNEL)).thenReturn(false);

        assertThatThrownBy(() -> read(null, null, null, null)).isInstanceOf(MessageAccessDeniedException.class);
        verifyNoInteractions(messages);
    }

    @Test
    void afterIsPassedThrough() {
        when(messages.readAfter(CHANNEL, MessageId.of(10), 20)).thenReturn(messages(12, 11));

        assertThat(read(null, 10L, null, 20)).containsExactly(12L, 11L);
        verify(messages).readAfter(any(), any(), anyInt());
    }

    @Test
    void eachMessageCarriesItsReactionsAsTheReaderSeesThem() {
        when(messages.readBefore(CHANNEL, null, 50)).thenReturn(messages(12, 11));
        when(reactions.summaries(CHANNEL, List.of(MessageId.of(12), MessageId.of(11)), READER))
                .thenReturn(Map.of(MessageId.of(11), List.of(
                        new ReactionSummary(Emoji.of("👍"), 2, true), new ReactionSummary(Emoji.of("🔥"), 1, false))));

        List<MessageView> page = service.handle(new Query(READER.value(), CHANNEL.value(), null, null, null, null))
                .messages();

        assertThat(page.get(0).reactions()).isEmpty();
        assertThat(page.get(1).reactions())
                .containsExactly(new ReactionView("👍", 2, true), new ReactionView("🔥", 1, false));
    }

    @Test
    void anEmptyPageReadsNoReactions() {
        when(messages.readBefore(CHANNEL, null, 50)).thenReturn(List.of());

        assertThat(read(null, null, null, null)).isEmpty();
        verifyNoInteractions(reactions);
    }

    private List<Long> read(Long before, Long after, Long around, Integer limit) {
        return service.handle(new Query(READER.value(), CHANNEL.value(), before, after, around, limit))
                .messages()
                .stream()
                .map(MessageView::id)
                .toList();
    }

    private static List<Message> messages(long... ids) {
        return LongStream.of(ids).mapToObj(ReadHistoryServiceTest::message).toList();
    }

    private static Message message(long id) {
        return new Message(
                MessageId.of(id), CHANNEL, UserId.of(9), MessageContent.of("hi"), null, List.of(), null);
    }
}
