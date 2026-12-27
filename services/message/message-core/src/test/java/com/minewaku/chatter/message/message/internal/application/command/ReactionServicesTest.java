package com.minewaku.chatter.message.message.internal.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.message.api.command.AddReactionUseCase;
import com.minewaku.chatter.message.message.api.command.RemoveReactionUseCase;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException.Reason;
import com.minewaku.chatter.message.message.api.exception.MessageNotFoundException;
import com.minewaku.chatter.message.message.api.query.ListReactionUsersUseCase;
import com.minewaku.chatter.message.message.internal.application.query.ListReactionUsersService;
import com.minewaku.chatter.message.message.internal.model.Emoji;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageContent;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.Reaction;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess.Role;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.MessageEventPublisher;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.message.internal.port.repository.ReactionRepository;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Adding, removing and listing reactions: who may, the emoji limit, and announcing only real changes. */
class ReactionServicesTest {

    private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");
    private static final ChannelId CHANNEL = ChannelId.of(200);
    private static final GuildId GUILD = GuildId.of(100);
    private static final MessageId MESSAGE = MessageId.of(5000);
    private static final MessageId MISSING = MessageId.of(5001);
    private static final UserId OWNER = UserId.of(1);
    private static final UserId MEMBER = UserId.of(2);
    private static final UserId OTHER = UserId.of(3);
    private static final UserId STRANGER = UserId.of(9);
    private static final Emoji THUMBS_UP = Emoji.of("👍");

    private final MessageRepository messages = mock(MessageRepository.class);
    private final ReactionRepository reactions = mock(ReactionRepository.class);
    private final ChannelMembership membership = mock(ChannelMembership.class);
    private final MessageEventPublisher events = mock(MessageEventPublisher.class);
    private AddReactionService add;
    private RemoveReactionService remove;
    private ListReactionUsersService list;

    @BeforeEach
    void setUp() {
        add = new AddReactionService(
                messages, reactions, membership, events, Clock.fixed(NOW, ZoneOffset.UTC));
        remove = new RemoveReactionService(messages, reactions, membership, events);
        list = new ListReactionUsersService(messages, reactions, membership);
        when(messages.find(CHANNEL, MESSAGE)).thenReturn(Optional.of(new Message(
                MESSAGE, CHANNEL, MEMBER, MessageContent.of("hi"), null, List.of(), null)));
        when(messages.find(CHANNEL, MISSING)).thenReturn(Optional.empty());
        when(membership.accessOf(OWNER, CHANNEL)).thenReturn(new ChannelAccess(GUILD, Role.OWNER));
        when(membership.accessOf(MEMBER, CHANNEL)).thenReturn(new ChannelAccess(GUILD, Role.MEMBER));
        when(membership.accessOf(OTHER, CHANNEL)).thenReturn(new ChannelAccess(GUILD, Role.MEMBER));
        when(membership.accessOf(STRANGER, CHANNEL)).thenReturn(ChannelAccess.NONE);
        when(membership.canPost(any(), any())).thenCallRealMethod();
        when(reactions.emojiOf(CHANNEL, MESSAGE)).thenReturn(List.of());
    }

    @Test
    void aMemberAddsAReactionAndItIsAnnounced() {
        Reaction expected = new Reaction(CHANNEL, MESSAGE, THUMBS_UP, MEMBER, NOW);
        when(reactions.add(expected)).thenReturn(true);

        assertThat(add(MEMBER, MESSAGE, "👍").added()).isTrue();

        verify(events).reactionAdded(GUILD, expected);
    }

    @Test
    void addingAReactionAlreadyThereIsNotAnnouncedAgain() {
        when(reactions.add(any())).thenReturn(false);

        assertThat(add(MEMBER, MESSAGE, "👍").added()).isFalse();

        verify(events, never()).reactionAdded(any(), any());
    }

    @Test
    void aFailedAnnouncementDoesNotFailTheAdd() {
        when(reactions.add(any())).thenReturn(true);
        doThrow(new IllegalStateException("broker down")).when(events).reactionAdded(any(), any());

        assertThat(add(MEMBER, MESSAGE, "👍").added()).isTrue();
    }

    @Test
    void aNewEmojiPastTheLimitIsRefused() {
        List<Emoji> twenty = twentyEmoji();
        when(reactions.emojiOf(CHANNEL, MESSAGE)).thenReturn(twenty);

        assertThatThrownBy(() -> add(MEMBER, MESSAGE, "👍"))
                .isInstanceOfSatisfying(InvalidValueException.class,
                        e -> assertThat(e.rule()).isEqualTo("reaction_limit"));
        verify(reactions, never()).add(any());
    }

    @Test
    void anExistingEmojiIsAddedAtTheLimit() {
        List<Emoji> twenty = new ArrayList<>(twentyEmoji().subList(0, 19));
        twenty.add(THUMBS_UP);
        when(reactions.emojiOf(CHANNEL, MESSAGE)).thenReturn(twenty);
        when(reactions.add(any())).thenReturn(true);

        assertThat(add(OTHER, MESSAGE, "👍").added()).isTrue();
    }

    @Test
    void notAnEmojiIsRefused() {
        assertThatThrownBy(() -> add(MEMBER, MESSAGE, "abc"))
                .isInstanceOfSatisfying(InvalidValueException.class,
                        e -> assertThat(e.rule()).isEqualTo("emoji_invalid"));
        verifyNoInteractions(reactions);
    }

    @Test
    void aMissingMessageIsNotFound() {
        assertThatThrownBy(() -> add(MEMBER, MISSING, "👍")).isInstanceOf(MessageNotFoundException.class);
        assertThatThrownBy(() -> remove(MEMBER, MISSING, "👍", MEMBER)).isInstanceOf(MessageNotFoundException.class);
        assertThatThrownBy(() -> list(MEMBER, MISSING, null)).isInstanceOf(MessageNotFoundException.class);
        verifyNoInteractions(reactions);
    }

    @Test
    void aStrangerLearnsNothingEvenWithABadEmoji() {
        assertDenied(() -> add(STRANGER, MISSING, "abc"), Reason.NOT_A_MEMBER);
        assertDenied(() -> remove(STRANGER, MISSING, "abc", STRANGER), Reason.NOT_A_MEMBER);
        assertDenied(() -> list(STRANGER, MISSING, null), Reason.NOT_A_MEMBER);
        verify(messages, never()).find(any(), any());
        verifyNoInteractions(reactions);
    }

    @Test
    void aMemberRemovesTheirOwnAndItIsAnnounced() {
        when(reactions.remove(CHANNEL, MESSAGE, THUMBS_UP, MEMBER)).thenReturn(true);

        assertThat(remove(MEMBER, MESSAGE, "👍", MEMBER).removed()).isTrue();

        verify(events).reactionRemoved(GUILD, CHANNEL, MESSAGE, THUMBS_UP, MEMBER);
    }

    @Test
    void removingAReactionNotThereIsNotAnnounced() {
        when(reactions.remove(CHANNEL, MESSAGE, THUMBS_UP, MEMBER)).thenReturn(false);

        assertThat(remove(MEMBER, MESSAGE, "👍", MEMBER).removed()).isFalse();

        verify(events, never()).reactionRemoved(any(), any(), any(), any(), any());
    }

    @Test
    void theOwnerRemovesAnotherMembersReaction() {
        when(reactions.remove(CHANNEL, MESSAGE, THUMBS_UP, MEMBER)).thenReturn(true);

        assertThat(remove(OWNER, MESSAGE, "👍", MEMBER).removed()).isTrue();

        verify(events).reactionRemoved(GUILD, CHANNEL, MESSAGE, THUMBS_UP, MEMBER);
    }

    @Test
    void anotherMemberDoesNotRemoveSomeoneElsesReaction() {
        assertDenied(() -> remove(OTHER, MESSAGE, "👍", MEMBER), Reason.NOT_THE_OWNER);
        verifyNoInteractions(reactions);
    }

    @Test
    void membersListWhoReactedPagedByUserId() {
        when(reactions.users(CHANNEL, MESSAGE, THUMBS_UP, OWNER, 2)).thenReturn(List.of(MEMBER, OTHER));

        assertThat(list.handle(new ListReactionUsersUseCase.Query(
                        OTHER.value(), CHANNEL.value(), MESSAGE.value(), "👍", OWNER.value(), 2))
                .userIds())
                .containsExactly(2L, 3L);
    }

    @Test
    void theListLimitDefaultsAndIsBounded() {
        when(reactions.users(any(), any(), any(), any(), anyInt())).thenReturn(List.of());

        list(MEMBER, MESSAGE, null);
        verify(reactions).users(CHANNEL, MESSAGE, THUMBS_UP, null, ListReactionUsersUseCase.DEFAULT_LIMIT);

        for (int bad : new int[] {0, 101}) {
            assertThatThrownBy(() -> list(MEMBER, MESSAGE, bad))
                    .isInstanceOfSatisfying(InvalidValueException.class,
                            e -> assertThat(e.rule()).isEqualTo("reaction_users_limit"));
        }
    }

    private AddReactionUseCase.Result add(UserId caller, MessageId message, String emoji) {
        return add.handle(new AddReactionUseCase.Command(caller.value(), CHANNEL.value(), message.value(), emoji));
    }

    private RemoveReactionUseCase.Result remove(UserId caller, MessageId message, String emoji, UserId reactor) {
        return remove.handle(new RemoveReactionUseCase.Command(
                caller.value(), CHANNEL.value(), message.value(), emoji, reactor.value()));
    }

    private ListReactionUsersUseCase.Result list(UserId caller, MessageId message, Integer limit) {
        return list.handle(new ListReactionUsersUseCase.Query(
                caller.value(), CHANNEL.value(), message.value(), "👍", null, limit));
    }

    private static void assertDenied(Runnable call, Reason reason) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(MessageAccessDeniedException.class,
                        e -> assertThat(e.reason()).isEqualTo(reason));
    }

    /** Twenty different emoji, none of them 👍: the clock faces 🕐 to 🕛 and the moon phases 🌑 to 🌘. */
    private static List<Emoji> twentyEmoji() {
        List<Emoji> emoji = new ArrayList<>();
        IntStream.range(0, 12).forEach(i -> emoji.add(Emoji.of(Character.toString(0x1F550 + i))));
        IntStream.range(0, 8).forEach(i -> emoji.add(Emoji.of(Character.toString(0x1F311 + i))));
        return emoji;
    }
}
