package com.minewaku.chatter.message.guild.api.view;

import java.time.Instant;

/** {@code owner} is true for the guild's owner. */
public record MemberView(long userId, Instant joinedAt, boolean owner) {}
