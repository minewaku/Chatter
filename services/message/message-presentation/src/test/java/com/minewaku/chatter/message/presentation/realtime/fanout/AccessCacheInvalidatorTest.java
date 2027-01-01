package com.minewaku.chatter.message.presentation.realtime.fanout;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.ChannelDeleted;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.GuildDeleted;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.MemberChanged;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.UnknownChange;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Which guild events take access away, and what happens with one that cannot say whose. */
class AccessCacheInvalidatorTest {

    private final ApplyMembershipChangeUseCase applyChange = mock(ApplyMembershipChangeUseCase.class);
    private final AccessCacheInvalidator invalidator =
            new AccessCacheInvalidator(applyChange, JsonMapper.builder().build());

    @Test
    void aRemovedMemberIsForgotten() {
        invalidator.onGuildEvent("MemberRemoved", "{\"guildId\":\"1\",\"userId\":\"8\",\"reason\":\"KICKED\"}");

        verify(applyChange).handle(new MemberChanged(1, 8));
    }

    @Test
    void bothOwnersAreForgottenOnATransfer() {
        invalidator.onGuildEvent(
                "OwnershipTransferred", "{\"guildId\":\"1\",\"previousOwnerId\":\"7\",\"newOwnerId\":\"8\"}");

        verify(applyChange).handle(new MemberChanged(1, 7));
        verify(applyChange).handle(new MemberChanged(1, 8));
    }

    @Test
    void deletedChannelsAndGuildsAreForgotten() {
        invalidator.onGuildEvent("ChannelDeleted", "{\"guildId\":\"1\",\"channelId\":\"10\"}");
        invalidator.onGuildEvent("GuildDeleted", "{\"guildId\":\"1\"}");

        verify(applyChange).handle(new ChannelDeleted(10));
        verify(applyChange).handle(new GuildDeleted(1));
    }

    @Test
    void joiningAndUpdatesChangeNothing() {
        invalidator.onGuildEvent("MemberAdded", "{\"guildId\":\"1\",\"userId\":\"8\"}");
        invalidator.onGuildEvent("GuildUpdated", "{\"guildId\":\"1\",\"guild\":{}}");
        invalidator.onGuildEvent("ChannelCreated", "{\"guildId\":\"1\",\"channel\":{}}");
        invalidator.onGuildEvent("MemberRemoved", null); // a tombstone

        verifyNoInteractions(applyChange);
    }

    @Test
    void anEventThatCannotSayWhoseAccessItTakesClearsEverything() {
        invalidator.onGuildEvent("MemberRemoved", "{\"guildId\":\"1\"}");
        invalidator.onGuildEvent("GuildDeleted", "not json");

        verify(applyChange, times(2)).handle(new UnknownChange());
        verify(applyChange, never()).handle(any(MemberChanged.class));
    }
}
