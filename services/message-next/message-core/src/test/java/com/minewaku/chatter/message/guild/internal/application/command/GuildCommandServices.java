package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.internal.application.FakeGuildIcons;
import com.minewaku.chatter.message.guild.internal.application.FakeGuildStore;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildIconPolicy;
import com.minewaku.chatter.message.message.api.command.RequestChannelPurgeUseCase;
import com.minewaku.chatter.message.shared.port.LongIdGenerator;
import java.time.Clock;
import java.util.UUID;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/** Builds the command services over one {@link FakeGuildStore}, including those with package-private constructors. */
public record GuildCommandServices(
        GuildAccess access,
        FakeGuildStore store,
        FakeGuildIcons icons,
        RequestChannelPurgeUseCase purge,
        LongIdGenerator ids,
        Clock clock) {

    public UpdateGuildService updateGuild() {
        return new UpdateGuildService(access, store, store, store, clock);
    }

    public DeleteGuildService deleteGuild() {
        return new DeleteGuildService(access, store, store, purge, icons, store, clock);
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

    public RequestGuildIconUploadService requestIcon(GuildIconPolicy policy) {
        return new RequestGuildIconUploadService(
                access, icons, icons, policy, () -> UUID.randomUUID().toString(), clock);
    }

    public CommitGuildIconService commitIcon(GuildIconPolicy policy) {
        return new CommitGuildIconService(access, store, store, icons, icons, store, policy, clock, transaction());
    }

    public RemoveGuildIconService removeIcon() {
        return new RemoveGuildIconService(access, store, icons, store, clock);
    }

    public SweepGuildIconsService sweepIcons(GuildIconPolicy policy, Clock at) {
        return new SweepGuildIconsService(icons, store, icons, policy, at, transaction());
    }

    /** Runs the callback directly: the fakes have no transactions. */
    private static TransactionTemplate transaction() {
        return new TransactionTemplate(new AbstractPlatformTransactionManager() {
            @Override
            protected Object doGetTransaction() {
                return new Object();
            }

            @Override
            protected void doBegin(Object transaction, TransactionDefinition definition) {}

            @Override
            protected void doCommit(DefaultTransactionStatus status) {}

            @Override
            protected void doRollback(DefaultTransactionStatus status) {}
        });
    }
}
