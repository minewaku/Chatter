package com.minewaku.chatter.message.presentation.guild.dto;

import com.minewaku.chatter.message.guild.api.view.MemberView;
import java.time.Instant;

/** Names and avatars come from the profile service. */
public record MemberResponse(String userId, Instant joinedAt, boolean owner) {

    public static MemberResponse from(MemberView view) {
        return new MemberResponse(Long.toString(view.userId()), view.joinedAt(), view.owner());
    }
}
