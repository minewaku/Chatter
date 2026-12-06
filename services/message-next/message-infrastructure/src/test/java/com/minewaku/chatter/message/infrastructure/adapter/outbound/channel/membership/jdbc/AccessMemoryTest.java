package com.minewaku.chatter.message.infrastructure.adapter.outbound.channel.membership.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import com.minewaku.chatter.message.infrastructure.adapter.outbound.channel.membership.jdbc.AccessMemory.Key;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess.Role;
import com.minewaku.chatter.message.shared.model.GuildId;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What is remembered, for how long, and that a lookup racing a forget never stores what it read. */
class AccessMemoryTest {

    private static final Key KEY = new Key(8, 10);
    private static final ChannelAccess MEMBER = new ChannelAccess(GuildId.of(1), Role.MEMBER);

    private final AtomicLong now = new AtomicLong();
    private final AtomicInteger reads = new AtomicInteger();
    private AccessMemory memory;

    @BeforeEach
    void enabled() {
        memory = new AccessMemory(Duration.ofMinutes(5), 3, now::get);
        memory.enable();
    }

    private Supplier<ChannelAccess> database(ChannelAccess answer) {
        return () -> {
            reads.incrementAndGet();
            return answer;
        };
    }

    @Test
    void accessIsRememberedUntilItExpires() {
        memory.get(KEY, database(MEMBER));
        now.addAndGet(Duration.ofMinutes(5).toNanos() - 1);
        assertThat(memory.get(KEY, database(ChannelAccess.NONE))).isEqualTo(MEMBER);

        now.incrementAndGet();
        assertThat(memory.get(KEY, database(ChannelAccess.NONE))).isEqualTo(ChannelAccess.NONE);
        assertThat(reads).hasValue(2);
    }

    @Test
    void noAccessIsNotRemembered() {
        memory.get(KEY, database(ChannelAccess.NONE));
        memory.get(KEY, database(ChannelAccess.NONE));

        assertThat(reads).hasValue(2);
        assertThat(memory.size()).isZero();
    }

    @Test
    void nothingIsRememberedWhileDisabled() {
        memory.disable();
        memory.get(KEY, database(MEMBER));

        assertThat(memory.size()).isZero();
    }

    @Test
    void disablingForgetsEverything() {
        memory.get(KEY, database(MEMBER));
        memory.disable();
        memory.enable();

        assertThat(memory.size()).isZero();
    }

    @Test
    void aLookupThatRacedAForgetStoresNothing() {
        ChannelAccess read = memory.get(KEY, () -> {
            memory.forget((key, access) -> true); // the kick is announced while the old row is being read
            return MEMBER;
        });

        assertThat(read).isEqualTo(MEMBER);
        assertThat(memory.size()).isZero();
    }

    @Test
    void aLookupThatRacedEnablingStoresNothing() {
        memory.disable();
        memory.get(KEY, () -> {
            memory.enable(); // read before the feed was trusted
            return MEMBER;
        });

        assertThat(memory.size()).isZero();
    }

    @Test
    void forgettingRemovesOnlyWhatMatches() {
        memory.get(KEY, database(MEMBER));
        memory.get(new Key(9, 10), database(MEMBER));

        memory.forget((key, access) -> key.userId() == 9);

        assertThat(memory.size()).isEqualTo(1);
        assertThat(memory.get(KEY, database(ChannelAccess.NONE))).isEqualTo(MEMBER);
    }

    @Test
    void aFullMemoryStartsOver() {
        for (int user = 1; user <= 3; user++) {
            memory.get(new Key(user, 10), database(MEMBER));
        }
        memory.get(new Key(4, 10), database(MEMBER));

        assertThat(memory.size()).isEqualTo(1);
    }
}
