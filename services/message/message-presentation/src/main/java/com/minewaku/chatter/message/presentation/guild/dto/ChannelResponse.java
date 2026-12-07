package com.minewaku.chatter.message.presentation.guild.dto;

import com.minewaku.chatter.message.guild.api.view.ChannelView;
import java.time.Instant;

/** Ids are strings: they do not fit in a JavaScript number. */
public record ChannelResponse(String id, String guildId, String name, String topic, Instant createdAt) {

    public static ChannelResponse from(ChannelView view) {
        return new ChannelResponse(
                Long.toString(view.id()), Long.toString(view.guildId()), view.name(), view.topic(), view.createdAt());
    }
}
