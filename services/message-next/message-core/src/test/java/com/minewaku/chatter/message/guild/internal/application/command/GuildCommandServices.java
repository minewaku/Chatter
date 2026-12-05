package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.internal.application.FakeGuildStore;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.message.api.command.RequestChannelPurgeUseCase;
import com.minewaku.chatter.message.shared.port.LongIdGenerator;
import java.time.Clock;

/** Builds the command services over one {@link FakeGuildStore}, including those with package-private constructors. */
public record GuildCommandServices(
        GuildAccess access, FakeGuildStore store, RequestChannelPurgeUseCase purge, LongIdGenerator ids, Clock clock) {

    public UpdateGuildService updateGuild() {
        return new UpdateGuildService(access, store, store, store, clock);
    }

    public DeleteGuildService deleteGuild() {
        return new DeleteGuildService(access, store, store, purge, store, clock);
    }

    public CreateChannelService createChannel() {
        return new CreateChannelService(access, store, store, ids, clock);
    }

    public UpdateChannelService updateChannel() {
        return new UpdateChannelService(new ChannelOwnerAccess(access, store), store, store, clock);
    }

    public DeleteChannelService deleteChannel() {
        return new DeleteChannelService(new ChannelOwnerAccess(access, store), store, purge, store, clock);
    }
}
