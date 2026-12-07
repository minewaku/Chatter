package com.minewaku.chatter.message.message.internal.application.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.query.ListMembersUseCase;
import com.minewaku.chatter.message.guild.api.view.MemberView;
import com.minewaku.chatter.message.message.api.query.ListOnlineMembersUseCase;
import com.minewaku.chatter.message.message.internal.port.PresenceStore;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** Every page of members is asked about, the caller's membership is checked by the guild context. */
class ListOnlineMembersServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");

    private final ListMembersUseCase members = mock(ListMembersUseCase.class);
    private final PresenceStore store = mock(PresenceStore.class);
    private final ListOnlineMembersService service =
            new ListOnlineMembersService(members, store, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void readsEveryPageAndKeepsTheLiveOnes() {
        int max = ListMembersUseCase.MAX_LIMIT;
        when(members.handle(new ListMembersUseCase.Query(7, 100, null, max))).thenReturn(page(1, max));
        when(members.handle(new ListMembersUseCase.Query(7, 100, (long) max, max))).thenReturn(page(max + 1, 3));
        when(store.online(any(), eq(NOW))).thenAnswer(invocation -> {
            Collection<UserId> asked = invocation.getArgument(0);
            return asked.stream().filter(id -> id.value() % 500 == 0 || id.value() == max + 2).collect(Collectors.toSet());
        });

        var result = service.handle(new ListOnlineMembersUseCase.Query(7, 100));

        assertThat(result.onlineUserIds()).containsExactly(500L, 1000L, (long) max + 2);
    }

    @Test
    void anEmptyGuildAsksNothing() {
        when(members.handle(any())).thenReturn(new ListMembersUseCase.Result(List.of()));

        assertThat(service.handle(new ListOnlineMembersUseCase.Query(7, 100)).onlineUserIds()).isEmpty();
        verifyNoInteractions(store);
    }

    @Test
    void aStrangerIsRefusedByTheGuildContext() {
        when(members.handle(any()))
                .thenThrow(new GuildAccessDeniedException(GuildAccessDeniedException.Reason.NOT_A_MEMBER));

        assertThatThrownBy(() -> service.handle(new ListOnlineMembersUseCase.Query(7, 100)))
                .isInstanceOf(GuildAccessDeniedException.class);
        verifyNoInteractions(store);
    }

    private static ListMembersUseCase.Result page(long from, int size) {
        return new ListMembersUseCase.Result(LongStream.range(from, from + size)
                .mapToObj(id -> new MemberView(id, NOW, false))
                .toList());
    }
}
