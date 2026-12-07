package com.minewaku.chatter.message.presentation.presence.dto;

/** One member's status; ids travel as strings. */
public record PresenceResponse(String userId, String status) {

    public static PresenceResponse online(long userId) {
        return new PresenceResponse(Long.toString(userId), "online");
    }
}
