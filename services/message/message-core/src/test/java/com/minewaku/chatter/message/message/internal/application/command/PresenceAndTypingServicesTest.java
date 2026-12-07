package com.minewaku.chatter.message.message.internal.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.guild.api.query.ListMyGuildsUseCase;
import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.message.api.command.ConnectPresenceUseCase;
import com.minewaku.chatter.message.message.api.command.DisconnectPresenceUseCase;
import com.minewaku.chatter.message.message.api.command.StartTypingUseCase;
import com.minewaku.chatter.message.message.api.command.SweepPresenceUseCase;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.internal.model.PresenceStatus;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess.Role;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.PresenceStore;
import com.minewaku.chatter.message.message.internal.port.RealtimeSignalPublisher;
import com.minewaku.chatter.message.message.internal.port.TypingThrottle;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Presence is announced on a user's first and last live session only; typing once per interval, members only. */
class PresenceAndTypingServicesTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final UserId USER = UserId.of(7);
    private static final ChannelId CHANNEL = ChannelId.of(200);
    private static final GuildId GUILD = GuildId.of(100);
    private static final PresencePolicy POLICY = new PresencePolicy(Duration.ofSeconds(90), Duration.ofSeconds(5), 50);

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final PresenceStore store = mock(PresenceStore.class);
    private final RealtimeSignalPublisher signals = mock(RealtimeSignalPublisher.class);
    private final ListMyGuildsUseCase myGuilds = mock(ListMyGuildsUseCase.class);
    private final ChannelMembership membership = mock(ChannelMembership.class);
    private final TypingThrottle throttle = mock(TypingThrottle.class);
    private final PresenceAnnouncer announcer = new PresenceAnnouncer(myGuilds, signals);

    @BeforeEach
    void guilds() {
        when(myGuilds.handle(new ListMyGuildsUseCase.Query(7)))
                .thenReturn(new ListMyGuildsUseCase.Result(List.of(guild(100), guild(101))));
    }

    @Test
    void theFirstSessionAnnouncesOnlineToTheUsersGuilds() {
        when(store.touch(USER, "s1", NOW.plusSeconds(90), NOW)).thenReturn(true);

        var result = new ConnectPresenceService(store, announcer, POLICY, clock)
                .handle(new ConnectPresenceUseCase.Command(7, "s1"));

        assertThat(result.cameOnline()).isTrue();
        verify(signals).presenceChanged(USER, PresenceStatus.ONLINE, List.of(GuildId.of(100), GuildId.of(101)));
    }

    @Test
    void aRenewalOrASecondSessionAnnouncesNothing() {
        when(store.touch(any(), any(), any(), any())).thenReturn(false);

        var result = new ConnectPresenceService(store, announcer, POLICY, clock)
                .handle(new ConnectPresenceUseCase.Command(7, "s2"));

        assertThat(result.cameOnline()).isFalse();
        verifyNoInteractions(signals, myGuilds);
    }

    @Test
    void theLastSessionAnnouncesOffline() {
        when(store.leave(USER, "s1", NOW)).thenReturn(true);

        var result = new DisconnectPresenceService(store, announcer, clock)
                .handle(new DisconnectPresenceUseCase.Command(7, "s1"));

        assertThat(result.wentOffline()).isTrue();
        verify(signals).presenceChanged(USER, PresenceStatus.OFFLINE, List.of(GuildId.of(100), GuildId.of(101)));
    }

    @Test
    void aUserInNoGuildIsNotAnnounced() {
        when(myGuilds.handle(any())).thenReturn(new ListMyGuildsUseCase.Result(List.of()));
        when(store.leave(USER, "s1", NOW)).thenReturn(true);

        new DisconnectPresenceService(store, announcer, clock).handle(new DisconnectPresenceUseCase.Command(7, "s1"));

        verifyNoInteractions(signals);
    }

    @Test
    void aFailedAnnouncementDoesNotFailTheCall() {
        when(store.touch(any(), any(), any(), any())).thenReturn(true);
        doThrow(new IllegalStateException("kafka down")).when(signals).presenceChanged(any(), any(), any());

        var result = new ConnectPresenceService(store, announcer, POLICY, clock)
                .handle(new ConnectPresenceUseCase.Command(7, "s1"));

        assertThat(result.cameOnline()).isTrue();
    }

    @Test
    void aBlankSessionKeyIsRefused() {
        assertThatThrownBy(() -> new ConnectPresenceService(store, announcer, POLICY, clock)
                        .handle(new ConnectPresenceUseCase.Command(7, " ")))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(store);
    }

    @Test
    void theSweepAnnouncesEveryUserItLeftOffline() {
        when(store.expire(NOW, 50)).thenReturn(List.of(USER, UserId.of(8)));
        when(myGuilds.handle(new ListMyGuildsUseCase.Query(8)))
                .thenReturn(new ListMyGuildsUseCase.Result(List.of(guild(100))));

        var result = new SweepPresenceService(store, announcer, POLICY, clock).handle(new SweepPresenceUseCase.Command());

        assertThat(result.wentOffline()).isEqualTo(2);
        verify(signals).presenceChanged(USER, PresenceStatus.OFFLINE, List.of(GuildId.of(100), GuildId.of(101)));
        verify(signals).presenceChanged(UserId.of(8), PresenceStatus.OFFLINE, List.of(GuildId.of(100)));
    }

    @Test
    void typingIsAnnouncedOncePerInterval() {
        when(membership.accessOf(USER, CHANNEL)).thenReturn(new ChannelAccess(GUILD, Role.MEMBER));
        when(throttle.tryAcquire(USER, CHANNEL, Duration.ofSeconds(5))).thenReturn(true, false);
        StartTypingService service = new StartTypingService(membership, throttle, signals, POLICY, clock);

        assertThat(service.handle(new StartTypingUseCase.Command(7, 200)).announced()).isTrue();
        assertThat(service.handle(new StartTypingUseCase.Command(7, 200)).announced()).isFalse();

        verify(signals).typingStarted(GUILD, CHANNEL, USER, NOW);
    }

    @Test
    void typingWhereTheCallerIsNoMemberIsRefused() {
        when(membership.accessOf(USER, CHANNEL)).thenReturn(ChannelAccess.NONE);
        StartTypingService service = new StartTypingService(membership, throttle, signals, POLICY, clock);

        assertThatThrownBy(() -> service.handle(new StartTypingUseCase.Command(7, 200)))
                .isInstanceOf(MessageAccessDeniedException.class);
        verifyNoInteractions(throttle, signals);
    }

    @Test
    void aFailingThrottleOnlyLosesTheHint() {
        when(membership.accessOf(USER, CHANNEL)).thenReturn(new ChannelAccess(GUILD, Role.OWNER));
        when(throttle.tryAcquire(any(), any(), any())).thenThrow(new IllegalStateException("redis down"));
        StartTypingService service = new StartTypingService(membership, throttle, signals, POLICY, clock);

        assertThat(service.handle(new StartTypingUseCase.Command(7, 200)).announced()).isFalse();
        verify(signals, never()).typingStarted(any(), any(), any(), any());
    }

    private static GuildView guild(long id) {
        return new GuildView(id, 1, "Guild", "", null, NOW, List.of());
    }
}
