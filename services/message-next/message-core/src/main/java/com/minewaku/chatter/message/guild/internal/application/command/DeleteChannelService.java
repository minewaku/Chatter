package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.DeleteChannelUseCase;
import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.ChannelDeleted;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.message.api.command.RequestChannelPurgeUseCase;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The purge is queued in the transaction that deletes the channel (research R11). */
@Service
public class DeleteChannelService implements DeleteChannelUseCase {

    private final ChannelOwnerAccess access;
    private final ChannelRepository channels;
    private final RequestChannelPurgeUseCase purge;
    private final GuildEventPublisher events;
    private final Clock clock;

    DeleteChannelService(
            ChannelOwnerAccess access,
            ChannelRepository channels,
            RequestChannelPurgeUseCase purge,
            GuildEventPublisher events,
            Clock clock) {
        this.access = access;
        this.channels = channels;
        this.purge = purge;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        Channel channel = access.lock(ChannelId.of(command.channelId()), UserId.of(command.userId()));
        purge.handle(new RequestChannelPurgeUseCase.Command(channel.id().value(), channel.createdAt()));
        channels.delete(channel.id());
        events.publish(new ChannelDeleted(channel.guildId(), channel.id(), clock.instant()));
        return new Result();
    }
}
