package com.minewaku.chatter.message.presentation.guild.dto;

import com.minewaku.chatter.message.guild.api.view.InviteView;
import java.time.Instant;

public record InviteResponse(
        String code,
        String guildId,
        String inviterId,
        Integer maxUses,
        int uses,
        Instant expiresAt,
        Instant createdAt) {

    public static InviteResponse from(InviteView view) {
        return new InviteResponse(
                view.code(),
                Long.toString(view.guildId()),
                Long.toString(view.inviterId()),
                view.maxUses(),
                view.uses(),
                view.expiresAt(),
                view.createdAt());
    }
}
