package com.minewaku.chatter.message.presentation.realtime.fanout;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.ChannelDeleted;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.FeedStarted;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.FeedStopped;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.GuildDeleted;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.MemberChanged;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import tools.jackson.databind.json.JsonMapper;

/** Which guild events take access away, and what happens with one that cannot say whose. */
class AccessChangesTest {

    private final ApplyMembershipChangeUseCase applyChange = mock(ApplyMembershipChangeUseCase.class);
    private final AccessChanges changes = new AccessChanges(applyChange, JsonMapper.builder().build());

    @Test
    void aRemovedMemberIsForgotten() {
        changes.onGuildEvent("MemberRemoved", "{\"guildId\":\"1\",\"userId\":\"8\",\"reason\":\"KICKED\"}");

        verify(applyChange).handle(new MemberChanged(1, 8));
    }

    @Test
    void bothOwnersAreForgottenOnATransfer() {
        changes.onGuildEvent(
                "OwnershipTransferred", "{\"guildId\":\"1\",\"previousOwnerId\":\"7\",\"newOwnerId\":\"8\"}");

        verify(applyChange).handle(new MemberChanged(1, 7));
        verify(applyChange).handle(new MemberChanged(1, 8));
    }

    @Test
    void deletedChannelsAndGuildsAreForgotten() {
        changes.onGuildEvent("ChannelDeleted", "{\"guildId\":\"1\",\"channelId\":\"10\"}");
        changes.onGuildEvent("GuildDeleted", "{\"guildId\":\"1\"}");

        verify(applyChange).handle(new ChannelDeleted(10));
        verify(applyChange).handle(new GuildDeleted(1));
    }

    @Test
    void joiningAndUpdatesChangeNothing() {
        changes.onGuildEvent("MemberAdded", "{\"guildId\":\"1\",\"userId\":\"8\"}");
        changes.onGuildEvent("GuildUpdated", "{\"guildId\":\"1\",\"guild\":{}}");
        changes.onGuildEvent("ChannelCreated", "{\"guildId\":\"1\",\"channel\":{}}");
        changes.onGuildEvent("MemberRemoved", null); // a tombstone

        verifyNoInteractions(applyChange);
    }

    @Test
    void anEventThatCannotSayWhoseAccessItTakesClearsEverything() {
        changes.onGuildEvent("MemberRemoved", "{\"guildId\":\"1\"}");
        changes.onGuildEvent("GuildDeleted", "not json");

        InOrder order = inOrder(applyChange);
        for (int i = 0; i < 2; i++) {
            order.verify(applyChange).handle(new FeedStopped());
            order.verify(applyChange).handle(new FeedStarted());
        }
        verify(applyChange, never()).handle(any(MemberChanged.class));
    }
}
