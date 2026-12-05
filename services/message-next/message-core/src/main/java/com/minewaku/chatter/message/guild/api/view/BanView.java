package com.minewaku.chatter.message.guild.api.view;

import java.time.Instant;

/** {@code reason} is null when none was given. */
public record BanView(long userId, String reason, long bannedBy, Instant bannedAt) {}
