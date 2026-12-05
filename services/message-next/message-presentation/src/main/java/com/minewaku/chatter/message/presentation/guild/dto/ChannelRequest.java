package com.minewaku.chatter.message.presentation.guild.dto;

/** Create: {@code name} required. Update: a missing field is left as it is, an empty topic clears it. */
public record ChannelRequest(String name, String topic) {}
