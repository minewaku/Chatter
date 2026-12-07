package com.minewaku.chatter.message.presentation.guild.dto;

import com.minewaku.chatter.message.guild.api.view.GuildView;
import java.time.Instant;
import java.util.List;

/**
 * A guild with its channels, oldest channel first. {@code iconId} is null without an icon; the client builds the
 * address from the public storage URL.
 */
public record GuildResponse(
        String id,
        String ownerId,
        String name,
        String description,
        String iconId,
        Instant createdAt,
        List<ChannelResponse> channels) {

    public static GuildResponse from(GuildView view) {
        return new GuildResponse(
                Long.toString(view.id()),
                Long.toString(view.ownerId()),
                view.name(),
                view.description(),
                view.iconId(),
                view.createdAt(),
                view.channels().stream().map(ChannelResponse::from).toList());
    }
}
