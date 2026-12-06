package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.CreateGuildUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildViews;
import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.ChannelName;
import com.minewaku.chatter.message.guild.internal.model.ChannelTopic;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildDescription;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildCreated;
import com.minewaku.chatter.message.guild.internal.model.GuildName;
import com.minewaku.chatter.message.guild.internal.model.Member;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.guild.internal.port.MemberRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import com.minewaku.chatter.message.shared.port.LongIdGenerator;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The guild, the owner's membership and the first channel are written in one transaction, with the announcement. */
@Service
public class CreateGuildService implements CreateGuildUseCase {

    static final String FIRST_CHANNEL = "general";

    private final GuildRepository guilds;
    private final ChannelRepository channels;
    private final MemberRepository members;
    private final GuildEventPublisher events;
    private final LongIdGenerator ids;
    private final Clock clock;

    public CreateGuildService(
            GuildRepository guilds,
            ChannelRepository channels,
            MemberRepository members,
            GuildEventPublisher events,
            LongIdGenerator ids,
            Clock clock) {
        this.guilds = guilds;
        this.channels = channels;
        this.members = members;
        this.events = events;
        this.ids = ids;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        UserId ownerId = UserId.of(command.userId());
        GuildName name = GuildName.of(command.name());
        GuildDescription description = GuildDescription.of(command.description());
        Instant now = clock.instant();

        Guild guild = new Guild(GuildId.of(ids.nextLong()), ownerId, name, description, null, now);
        Channel general = new Channel(
                ChannelId.of(ids.nextLong()), guild.id(), ChannelName.of(FIRST_CHANNEL), ChannelTopic.of(""), now);
        guilds.insert(guild);
        members.insert(new Member(guild.id(), ownerId, now));
        channels.insert(general);
        events.publish(new GuildCreated(guild, List.of(general), now));
        return new Result(GuildViews.of(guild, List.of(general)));
    }
}
