package com.minewaku.chatter.message.presentation.realtime.fanout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException.Reason;
import com.minewaku.chatter.message.guild.api.query.GetGuildUseCase;
import com.minewaku.chatter.message.guild.api.view.ChannelView;
import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.presentation.realtime.session.RealtimeSession;
import com.minewaku.chatter.message.presentation.realtime.session.SessionRegistry;
import com.minewaku.chatter.message.presentation.realtime.socket.FrameCodec;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Which session receives which frame (research R16, "Events"). */
class RealtimeDispatcherTest {

    private static final Instant T0 = Instant.parse("2026-12-06T10:00:00Z");
    private static final long GUILD = 101;
    private static final long ALICE = 1;
    private static final long BOB = 2;
    private static final long CAROL = 3;

    private final ObjectMapper json = JsonMapper.builder().build();
    private final SessionRegistry registry = new SessionRegistry();
    private final GetGuildUseCase getGuild = mock(GetGuildUseCase.class);
    private final RealtimeDispatcher dispatcher =
            new RealtimeDispatcher(registry, new FrameCodec(json), json, getGuild);
    private final AtomicInteger ids = new AtomicInteger();

    /** A ready session of {@code userId} in {@code guilds}; returns what it receives. */
    private List<String> connect(long userId, Long... guilds) throws IOException {
        List<String> received = new CopyOnWriteArrayList<>();
        WebSocketSession socket = mock(WebSocketSession.class);
        when(socket.getId()).thenReturn("s" + ids.incrementAndGet());
        when(socket.isOpen()).thenReturn(true);
        doAnswer(invocation -> received.add(((TextMessage) invocation.getArgument(0)).getPayload()))
                .when(socket)
                .sendMessage(any());
        RealtimeSession session = new RealtimeSession(socket, 10_000, 512 * 1024, T0);
        registry.opened(session);
        registry.identify(session, userId, () -> List.of(guilds));
        return received;
    }

    @Test
    void aMessageEventGoesAsIsToTheMembersOfItsGuild() throws IOException {
        List<String> alice = connect(ALICE, GUILD);
        List<String> stranger = connect(CAROL, 999L);
        String payload = "{\"id\":\"5\",\"guildId\":\"101\",\"channelId\":\"7\",\"nonce\":\"n1\"}";

        dispatcher.onMessageEvent("MessageCreated", payload);
        dispatcher.onMessageEvent("MessageEdited", payload);
        dispatcher.onMessageEvent("MessageDeleted", "{\"guildId\":\"101\",\"channelId\":\"7\",\"messageId\":\"5\"}");

        assertThat(alice)
                .containsExactly(
                        "{\"op\":\"DISPATCH\",\"t\":\"MESSAGE_CREATE\",\"d\":" + payload + "}",
                        "{\"op\":\"DISPATCH\",\"t\":\"MESSAGE_UPDATE\",\"d\":" + payload + "}",
                        "{\"op\":\"DISPATCH\",\"t\":\"MESSAGE_DELETE\",\"d\":"
                                + "{\"guildId\":\"101\",\"channelId\":\"7\",\"messageId\":\"5\"}}");
        assertThat(stranger).isEmpty();
    }

    @Test
    void reactionsGoAsIsToTheMembersOfTheGuild() throws IOException {
        List<String> alice = connect(ALICE, GUILD);
        List<String> stranger = connect(CAROL, 999L);
        String payload =
                "{\"guildId\":\"101\",\"channelId\":\"7\",\"messageId\":\"5\",\"userId\":\"2\",\"emoji\":\"👍\"}";

        dispatcher.onMessageEvent("MessageReactionAdded", payload);
        dispatcher.onMessageEvent("MessageReactionRemoved", payload);

        assertThat(alice)
                .containsExactly(
                        "{\"op\":\"DISPATCH\",\"t\":\"MESSAGE_REACTION_ADD\",\"d\":" + payload + "}",
                        "{\"op\":\"DISPATCH\",\"t\":\"MESSAGE_REACTION_REMOVE\",\"d\":" + payload + "}");
        assertThat(stranger).isEmpty();
    }

    @Test
    void unreadableEventsAreSkipped() throws IOException {
        List<String> alice = connect(ALICE, GUILD);

        dispatcher.onMessageEvent("MessageCreated", "not json");
        dispatcher.onMessageEvent("MessageCreated", "{\"id\":\"5\"}");
        dispatcher.onMessageEvent("MessagePinned", "{\"guildId\":\"101\"}");
        dispatcher.onMessageEvent(null, "{\"guildId\":\"101\"}");
        dispatcher.onGuildEvent("GuildUpdated", "[]");
        dispatcher.onGuildEvent("Unknown", "{\"guildId\":\"101\"}");

        assertThat(alice).isEmpty();
    }

    @Test
    void aJoiningMemberGetsTheGuildAndTheOthersGetTheMember() throws IOException {
        List<String> alice = connect(ALICE, GUILD);
        List<String> bob = connect(BOB);
        when(getGuild.handle(new GetGuildUseCase.Query(BOB, GUILD))).thenReturn(new GetGuildUseCase.Result(guild()));

        dispatcher.onGuildEvent(
                "MemberAdded", "{\"guildId\":\"101\",\"userId\":\"2\",\"joinedAt\":\"2026-12-06T10:00:00Z\"}");

        assertThat(alice)
                .containsExactly("{\"op\":\"DISPATCH\",\"t\":\"GUILD_MEMBER_ADD\",\"d\":{\"guildId\":\"101\","
                        + "\"userId\":\"2\",\"joinedAt\":\"2026-12-06T10:00:00Z\",\"owner\":false}}");
        assertThat(bob).singleElement().satisfies(frame -> {
            assertThat(json.readTree(frame).path("t").asString()).isEqualTo("GUILD_CREATE");
            assertThat(json.readTree(frame).path("d").path("id").asString()).isEqualTo("101");
            assertThat(json.readTree(frame).path("d").path("channels").get(0).path("name").asString())
                    .isEqualTo("general");
        });

        dispatcher.onMessageEvent("MessageCreated", "{\"guildId\":\"101\"}");
        assertThat(bob).hasSize(2);
    }

    @Test
    void aJoinThatNoLongerHoldsIsNotAnnouncedToTheUser() throws IOException {
        List<String> bob = connect(BOB);
        when(getGuild.handle(any())).thenThrow(new GuildAccessDeniedException(Reason.NOT_A_MEMBER));

        dispatcher.onGuildEvent("MemberAdded", "{\"guildId\":\"101\",\"userId\":\"2\"}");

        assertThat(bob).isEmpty();
        assertThat(registry.ofGuild(GUILD)).isEmpty();
    }

    @Test
    void theGuildIsNotReadForAUserWithoutASessionHere() {
        dispatcher.onGuildEvent("MemberAdded", "{\"guildId\":\"101\",\"userId\":\"2\"}");

        verify(getGuild, never()).handle(any());
    }

    @Test
    void theCreatorGetsTheNewGuild() throws IOException {
        List<String> alice = connect(ALICE);
        when(getGuild.handle(new GetGuildUseCase.Query(ALICE, GUILD))).thenReturn(new GetGuildUseCase.Result(guild()));

        dispatcher.onGuildEvent("GuildCreated", "{\"guildId\":\"101\",\"guild\":{\"id\":\"101\",\"ownerId\":\"1\"}}");

        assertThat(alice).singleElement().asString().contains("\"t\":\"GUILD_CREATE\"");
        assertThat(registry.ofGuild(GUILD)).hasSize(1);
    }

    @Test
    void aRemovedMemberLosesTheGuildAtOnce() throws IOException {
        List<String> alice = connect(ALICE, GUILD);
        List<String> bob = connect(BOB, GUILD);

        dispatcher.onGuildEvent("MemberRemoved", "{\"guildId\":\"101\",\"userId\":\"2\",\"reason\":\"KICKED\"}");
        dispatcher.onMessageEvent("MessageCreated", "{\"guildId\":\"101\"}");

        assertThat(bob)
                .containsExactly(
                        "{\"op\":\"DISPATCH\",\"t\":\"GUILD_DELETE\",\"d\":{\"guildId\":\"101\",\"reason\":\"KICKED\"}}");
        assertThat(alice)
                .containsExactly(
                        "{\"op\":\"DISPATCH\",\"t\":\"GUILD_MEMBER_REMOVE\",\"d\":{\"guildId\":\"101\",\"userId\":\"2\"}}",
                        "{\"op\":\"DISPATCH\",\"t\":\"MESSAGE_CREATE\",\"d\":{\"guildId\":\"101\"}}");
    }

    @Test
    void aDeletedGuildIsTakenFromEveryone() throws IOException {
        List<String> alice = connect(ALICE, GUILD);
        List<String> bob = connect(BOB, GUILD);

        dispatcher.onGuildEvent("GuildDeleted", "{\"guildId\":\"101\"}");

        String frame = "{\"op\":\"DISPATCH\",\"t\":\"GUILD_DELETE\",\"d\":{\"guildId\":\"101\",\"reason\":\"DELETED\"}}";
        assertThat(alice).containsExactly(frame);
        assertThat(bob).containsExactly(frame);
        assertThat(registry.ofGuild(GUILD)).isEmpty();
    }

    @Test
    void guildAndChannelChangesGoToTheMembers() throws IOException {
        List<String> alice = connect(ALICE, GUILD);

        dispatcher.onGuildEvent(
                "OwnershipTransferred",
                "{\"guildId\":\"101\",\"guild\":{\"id\":\"101\",\"ownerId\":\"2\"},\"previousOwnerId\":\"1\"}");
        dispatcher.onGuildEvent("GuildUpdated", "{\"guildId\":\"101\",\"guild\":{\"id\":\"101\",\"name\":\"New\"}}");
        dispatcher.onGuildEvent("ChannelCreated", "{\"guildId\":\"101\",\"channel\":{\"id\":\"7\"}}");
        dispatcher.onGuildEvent("ChannelUpdated", "{\"guildId\":\"101\",\"channel\":{\"id\":\"7\",\"name\":\"x\"}}");
        dispatcher.onGuildEvent("ChannelDeleted", "{\"guildId\":\"101\",\"channelId\":\"7\"}");

        assertThat(alice)
                .containsExactly(
                        "{\"op\":\"DISPATCH\",\"t\":\"GUILD_UPDATE\",\"d\":{\"id\":\"101\",\"ownerId\":\"2\"}}",
                        "{\"op\":\"DISPATCH\",\"t\":\"GUILD_UPDATE\",\"d\":{\"id\":\"101\",\"name\":\"New\"}}",
                        "{\"op\":\"DISPATCH\",\"t\":\"CHANNEL_CREATE\",\"d\":{\"id\":\"7\"}}",
                        "{\"op\":\"DISPATCH\",\"t\":\"CHANNEL_UPDATE\",\"d\":{\"id\":\"7\",\"name\":\"x\"}}",
                        "{\"op\":\"DISPATCH\",\"t\":\"CHANNEL_DELETE\",\"d\":{\"guildId\":\"101\",\"channelId\":\"7\"}}");
    }

    private static GuildView guild() {
        return new GuildView(
                GUILD, ALICE, "Guild", "", null, T0, List.of(new ChannelView(7, GUILD, "general", "", T0)));
    }
    @Test
    void typingGoesAsIsToTheMembersOfItsGuild() throws IOException {
        List<String> alice = connect(ALICE, GUILD);
        List<String> stranger = connect(CAROL, 999L);
        String payload =
                "{\"guildId\":\"101\",\"channelId\":\"7\",\"userId\":\"2\",\"timestamp\":\"2026-12-07T10:00:00Z\"}";

        dispatcher.onMessageEvent("TypingStarted", payload);

        assertThat(alice).containsExactly("{\"op\":\"DISPATCH\",\"t\":\"TYPING_START\",\"d\":" + payload + "}");
        assertThat(stranger).isEmpty();
    }

    @Test
    void presenceGoesOnceToEverySessionSharingAGuildWithoutTheGuildList() throws IOException {
        List<String> alice = connect(ALICE, GUILD, 102L);
        List<String> bob = connect(BOB, 102L);
        List<String> stranger = connect(CAROL, 999L);

        dispatcher.onMessageEvent(
                "PresenceUpdated", "{\"userId\":\"5\",\"status\":\"online\",\"guildIds\":[\"101\",\"102\"]}");

        String frame = "{\"op\":\"DISPATCH\",\"t\":\"PRESENCE_UPDATE\",\"d\":{\"userId\":\"5\",\"status\":\"online\"}}";
        assertThat(alice).containsExactly(frame);
        assertThat(bob).containsExactly(frame);
        assertThat(stranger).isEmpty();
    }

    @Test
    void aPresenceEventWithAnUnknownStatusIsSkipped() throws IOException {
        List<String> alice = connect(ALICE, GUILD);

        dispatcher.onMessageEvent("PresenceUpdated", "{\"userId\":\"5\",\"status\":\"away\",\"guildIds\":[\"101\"]}");

        assertThat(alice).isEmpty();
    }
}
