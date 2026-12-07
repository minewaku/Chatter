package com.minewaku.chatter.message.presentation.realtime.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketSession;

class SessionRegistryTest {

    private static final long USER = 7;
    private static final long G1 = 101;
    private static final long G2 = 102;
    private static final long G3 = 103;

    private final SessionRegistry registry = new SessionRegistry();
    private final AtomicInteger ids = new AtomicInteger();

    private RealtimeSession open() {
        WebSocketSession socket = mock(WebSocketSession.class);
        when(socket.getId()).thenReturn("s" + ids.incrementAndGet());
        when(socket.isOpen()).thenReturn(true);
        RealtimeSession session = new RealtimeSession(socket, 10_000, 512 * 1024, Instant.EPOCH);
        registry.opened(session);
        return session;
    }

    @Test
    void identifyRegistersTheSessionUnderItsUserAndGuilds() {
        RealtimeSession session = open();

        Set<Long> guilds = registry.identify(session, USER, () -> List.of(G1, G2));

        assertThat(guilds).containsExactlyInAnyOrder(G1, G2);
        assertThat(session.isReady()).isTrue();
        assertThat(registry.ofUser(USER)).containsExactly(session);
        assertThat(registry.ofGuild(G1)).containsExactly(session);
        assertThat(registry.ofGuild(G2)).containsExactly(session);
    }

    @Test
    void changesArrivingWhileGuildsAreReadAreReplayedOnTheSnapshot() {
        RealtimeSession session = open();

        Set<Long> guilds = registry.identify(session, USER, () -> {
            // the snapshot still holds G1, misses G3: both changes happened while it was read
            assertThat(registry.removeGuild(USER, G1)).isEmpty();
            assertThat(registry.addGuild(USER, G3)).isEmpty();
            return List.of(G1, G2);
        });

        assertThat(guilds).containsExactlyInAnyOrder(G2, G3);
        assertThat(registry.ofGuild(G1)).isEmpty();
        assertThat(registry.ofGuild(G3)).containsExactly(session);
    }

    @Test
    void replayingAChangeTheSnapshotAlreadyHoldsIsHarmless() {
        RealtimeSession session = open();

        Set<Long> guilds = registry.identify(session, USER, () -> {
            registry.addGuild(USER, G2);
            return List.of(G1, G2);
        });

        assertThat(guilds).containsExactlyInAnyOrder(G1, G2);
    }

    @Test
    void aSessionClosedWhileIdentifyingIsNotRegistered() {
        RealtimeSession session = open();

        Set<Long> guilds = registry.identify(session, USER, () -> {
            registry.closed(session);
            return List.of(G1);
        });

        assertThat(guilds).isNull();
        assertThat(registry.ofUser(USER)).isEmpty();
        assertThat(registry.ofGuild(G1)).isEmpty();
        assertThat(registry.all()).isEmpty();
    }

    @Test
    void aFailedReadLeavesNothingBehind() {
        RealtimeSession session = open();

        assertThatThrownBy(() -> registry.identify(session, USER, () -> {
                    throw new IllegalStateException("db down");
                }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(registry.ofUser(USER)).isEmpty();
        assertThat(registry.all()).isEmpty();
    }

    @Test
    void aSessionIdentifiesOnce() {
        RealtimeSession session = open();
        registry.identify(session, USER, () -> List.of(G1));

        assertThat(registry.identify(session, 8, () -> List.of(G2))).isNull();
        assertThat(registry.ofUser(8)).isEmpty();
        assertThat(registry.ofGuild(G2)).isEmpty();
    }

    @Test
    void membershipChangesReturnOnlyTheSessionsTheyChanged() {
        RealtimeSession first = open();
        RealtimeSession second = open();
        registry.identify(first, USER, () -> List.of(G1));
        registry.identify(second, USER, () -> List.of());

        assertThat(registry.addGuild(USER, G1)).containsExactly(second);
        assertThat(registry.ofGuild(G1)).containsExactlyInAnyOrder(first, second);

        assertThat(registry.removeGuild(USER, G1)).containsExactlyInAnyOrder(first, second);
        assertThat(registry.removeGuild(USER, G1)).isEmpty();
        assertThat(registry.ofGuild(G1)).isEmpty();
    }

    @Test
    void droppingAGuildTakesItFromEveryUser() {
        RealtimeSession mine = open();
        RealtimeSession theirs = open();
        registry.identify(mine, USER, () -> List.of(G1, G2));
        registry.identify(theirs, 8, () -> List.of(G1));

        assertThat(registry.dropGuild(G1)).containsExactlyInAnyOrder(mine, theirs);

        assertThat(registry.ofGuild(G1)).isEmpty();
        assertThat(mine.guildIds()).containsExactly(G2);
        assertThat(theirs.guildIds()).isEmpty();
    }

    @Test
    void closingRemovesTheSessionEverywhere() {
        RealtimeSession session = open();
        registry.identify(session, USER, () -> List.of(G1, G2));

        registry.closed(session);

        assertThat(registry.all()).isEmpty();
        assertThat(registry.ofUser(USER)).isEmpty();
        assertThat(registry.ofGuild(G1)).isEmpty();
        assertThat(registry.ofGuild(G2)).isEmpty();
        assertThat(registry.addGuild(USER, G3)).isEmpty();
    }
}
