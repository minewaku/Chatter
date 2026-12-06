package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.CreateChannelUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.application.GuildViews;
import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.ChannelName;
import com.minewaku.chatter.message.guild.internal.model.ChannelTopic;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.ChannelCreated;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import com.minewaku.chatter.message.shared.port.LongIdGenerator;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateChannelService implements CreateChannelUseCase {

    private final GuildAccess access;
    private final ChannelRepository channels;
    private final GuildEventPublisher events;
    private final LongIdGenerator ids;
    private final Clock clock;

    public CreateChannelService(
            GuildAccess access,
            ChannelRepository channels,
            GuildEventPublisher events,
            LongIdGenerator ids,
            Clock clock) {
        this.access = access;
        this.channels = channels;
        this.events = events;
        this.ids = ids;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        ChannelName name = ChannelName.of(command.name());
        ChannelTopic topic = ChannelTopic.of(command.topic());
        Guild guild =
                access.lock(GuildId.of(command.guildId()), UserId.of(command.userId()), Action.MANAGE_CHANNELS);
        Instant now = clock.instant();
        Channel channel = new Channel(ChannelId.of(ids.nextLong()), guild.id(), name, topic, now);
        channels.insert(channel);
        events.publish(new ChannelCreated(channel, now));
        return new Result(GuildViews.of(channel));
    }
}
