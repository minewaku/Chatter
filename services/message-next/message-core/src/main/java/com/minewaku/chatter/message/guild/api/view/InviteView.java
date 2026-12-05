package com.minewaku.chatter.message.guild.api.view;

import java.time.Instant;

/** {@code maxUses} null means no limit and {@code expiresAt} null means it never expires. */
public record InviteView(
        String code,
        long guildId,
        long inviterId,
        Integer maxUses,
        int uses,
        Instant expiresAt,
        Instant createdAt) {}
