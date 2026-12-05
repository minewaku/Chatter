package com.minewaku.chatter.message.presentation.guild.dto;

import com.minewaku.chatter.message.guild.api.view.BanView;
import java.time.Instant;

public record BanResponse(String userId, String reason, String bannedBy, Instant bannedAt) {

    public static BanResponse from(BanView view) {
        return new BanResponse(
                Long.toString(view.userId()), view.reason(), Long.toString(view.bannedBy()), view.bannedAt());
    }
}
