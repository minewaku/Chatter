package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.UpdateChannelUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildViews;
import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.ChannelName;
import com.minewaku.chatter.message.guild.internal.model.ChannelTopic;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.ChannelUpdated;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Nothing is written or announced when the values are already the ones asked for. */
@Service
public class UpdateChannelService implements UpdateChannelUseCase {

    private final ChannelOwnerAccess access;
    private final ChannelRepository channels;
    private final GuildEventPublisher events;
    private final Clock clock;

    UpdateChannelService(
            ChannelOwnerAccess access, ChannelRepository channels, GuildEventPublisher events, Clock clock) {
        this.access = access;
        this.channels = channels;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        ChannelName name = command.name() == null ? null : ChannelName.of(command.name());
        ChannelTopic topic = command.topic() == null ? null : ChannelTopic.of(command.topic());

        Channel current = access.lock(ChannelId.of(command.channelId()), UserId.of(command.userId()));
        Channel updated =
                current.withDetails(name == null ? current.name() : name, topic == null ? current.topic() : topic);
        if (!updated.equals(current)) {
            channels.update(updated);
            events.publish(new ChannelUpdated(updated, clock.instant()));
        }
        return new Result(GuildViews.of(updated));
    }
}
