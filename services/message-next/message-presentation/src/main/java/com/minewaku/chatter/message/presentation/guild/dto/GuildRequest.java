package com.minewaku.chatter.message.presentation.guild.dto;

/** Create: {@code name} required. Update: a missing field is left as it is, an empty description clears it. */
public record GuildRequest(String name, String description) {}
