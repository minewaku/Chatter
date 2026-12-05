package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import java.time.Instant;
import java.util.Objects;

/** A place inside one guild where messages are posted. {@code topic} is empty until it is set. */
public record Channel(ChannelId id, GuildId guildId, ChannelName name, ChannelTopic topic, Instant createdAt) {

    public Channel {
        Objects.requireNonNull(id, "channel id must not be null");
        Objects.requireNonNull(guildId, "guild id must not be null");
        Objects.requireNonNull(name, "channel name must not be null");
        Objects.requireNonNull(topic, "channel topic must not be null");
        Objects.requireNonNull(createdAt, "created at must not be null");
    }

    public boolean belongsTo(GuildId guild) {
        return guildId.equals(guild);
    }

    public Channel withDetails(ChannelName newName, ChannelTopic newTopic) {
        return new Channel(id, guildId, newName, newTopic, createdAt);
    }
}
