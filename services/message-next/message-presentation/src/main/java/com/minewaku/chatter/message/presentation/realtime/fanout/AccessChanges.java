package com.minewaku.chatter.message.presentation.realtime.fanout;

import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.ChannelDeleted;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.FeedStarted;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.FeedStopped;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.GuildDeleted;
import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase.MemberChanged;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Passes the guild events that take access away to the message context's membership cache (research R19), and tells it
 * when the feed stops or starts reading them. Runs on the feed's thread, before the event is dispatched to sessions.
 */
@Component
public class AccessChanges {

    private static final Logger log = LoggerFactory.getLogger(AccessChanges.class);

    private final ApplyMembershipChangeUseCase applyChange;
    private final ObjectMapper json;

    AccessChanges(ApplyMembershipChangeUseCase applyChange, ObjectMapper json) {
        this.applyChange = applyChange;
        this.json = json;
    }

    void onGuildEvent(String eventType, String payload) {
        if (payload == null) {
            return; // a tombstone carries no change
        }
        JsonNode event = read(payload);
        if (event == null) {
            forgetAll("an unreadable guild event");
            return;
        }
        long guildId = id(event, "guildId");
        switch (eventType == null ? "" : eventType) {
            case "MemberRemoved" -> member(guildId, id(event, "userId"));
            case "OwnershipTransferred" -> {
                member(guildId, id(event, "previousOwnerId"));
                member(guildId, id(event, "newOwnerId"));
            }
            case "ChannelDeleted" -> {
                long channelId = id(event, "channelId");
                if (channelId > 0) {
                    applyChange.handle(new ChannelDeleted(channelId));
                } else {
                    forgetAll("ChannelDeleted without a channel");
                }
            }
            case "GuildDeleted" -> {
                if (guildId > 0) {
                    applyChange.handle(new GuildDeleted(guildId));
                } else {
                    forgetAll("GuildDeleted without a guild");
                }
            }
            default -> {
                // joining needs nothing: only access that lets a user in is remembered
            }
        }
    }

    void feedStarted() {
        applyChange.handle(new FeedStarted());
    }

    void feedStopped() {
        applyChange.handle(new FeedStopped());
    }

    private void member(long guildId, long userId) {
        if (guildId > 0 && userId > 0) {
            applyChange.handle(new MemberChanged(guildId, userId));
        } else {
            forgetAll("a membership change without its ids");
        }
    }

    /** When an event cannot say whose access it takes away, everyone's is forgotten. */
    private void forgetAll(String why) {
        log.warn("membership cache cleared after {}", why);
        feedStopped();
        feedStarted();
    }

    private JsonNode read(String payload) {
        try {
            JsonNode node = json.readTree(payload);
            return node != null && node.isObject() ? node : null;
        } catch (JacksonException e) {
            return null;
        }
    }

    /** Ids travel as strings; 0 when absent or not a number. */
    private static long id(JsonNode node, String field) {
        try {
            return Long.parseLong(node.path(field).asString(""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
