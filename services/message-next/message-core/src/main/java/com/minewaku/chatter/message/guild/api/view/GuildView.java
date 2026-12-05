package com.minewaku.chatter.message.guild.api.view;

import java.time.Instant;
import java.util.List;

/**
 * A guild with its channels, oldest channel first. {@code description} is empty when not set and {@code iconId} null
 * without an icon.
 */
public record GuildView(
        long id,
        long ownerId,
        String name,
        String description,
        String iconId,
        Instant createdAt,
        List<ChannelView> channels) {

    public GuildView {
        channels = List.copyOf(channels);
    }
}
