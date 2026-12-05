package com.minewaku.chatter.message.presentation.guild.dto;

/** Both optional: no {@code maxUses} means no limit, no {@code expiresInSeconds} means it never expires. */
public record InviteRequest(Integer maxUses, Long expiresInSeconds) {}
