package com.minewaku.chatter.message.guild.api.view;

import java.time.Instant;

/** {@code topic} is empty when not set. */
public record ChannelView(long id, long guildId, String name, String topic, Instant createdAt) {}
