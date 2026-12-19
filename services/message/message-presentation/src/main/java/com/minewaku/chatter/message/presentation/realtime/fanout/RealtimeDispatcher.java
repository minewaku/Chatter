package com.minewaku.chatter.message.presentation.realtime.fanout;

import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.query.GetGuildUseCase;
import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.presentation.guild.dto.GuildResponse;
import com.minewaku.chatter.message.presentation.realtime.session.RealtimeSession;
import com.minewaku.chatter.message.presentation.realtime.session.SessionRegistry;
import com.minewaku.chatter.message.presentation.realtime.socket.Frames;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Turns the events of {@code message.message.v1} and {@code message.guild.v1} into {@code DISPATCH} frames for the
 * sessions of this instance (research R16, "Events"), and keeps the registry in step with membership.
 *
 * <p>Called from one thread, in the order of each partition; one guild's events share a partition, so they arrive in
 * order. An event this instance cannot read is logged and skipped: the others must still flow.
 */
@Component
public class RealtimeDispatcher {

    private static final Logger log = LoggerFactory.getLogger(RealtimeDispatcher.class);

    private final SessionRegistry registry;
    private final Frames frames;
    private final ObjectMapper json;
    private final GetGuildUseCase getGuild;

    RealtimeDispatcher(SessionRegistry registry, Frames frames, ObjectMapper json, GetGuildUseCase getGuild) {
        this.registry = registry;
        this.frames = frames;
        this.json = json;
        this.getGuild = getGuild;
    }

    /**
     * The payload is the {@code d} of the frame as is: the producer writes it in the client's shape. The same topic
     * carries typing, sent like a message event, and presence, see {@link #onPresence}.
     */
    public void onMessageEvent(String eventType, String payload) {
        if ("PresenceUpdated".equals(eventType)) {
            onPresence(payload);
            return;
        }
        String type = switch (eventType == null ? "" : eventType) {
            case "MessageCreated" -> "MESSAGE_CREATE";
            case "MessageEdited" -> "MESSAGE_UPDATE";
            case "MessageDeleted" -> "MESSAGE_DELETE";
            case "MessageReactionAdded" -> "MESSAGE_REACTION_ADD";
            case "MessageReactionRemoved" -> "MESSAGE_REACTION_REMOVE";
            case "TypingStarted" -> "TYPING_START";
            default -> null;
        };
        if (type == null) {
            log.debug("realtime skipped message event eventType={}", eventType);
            return;
        }
        JsonNode event = read(payload);
        if (event == null) {
            return;
        }
        long guildId = id(event, "guildId");
        if (guildId == 0) {
            log.warn("realtime skipped message event without a guild eventType={}", eventType);
            return;
        }
        broadcast(guildId, frames.dispatch(type, payload));
    }

    /**
     * {@code PRESENCE_UPDATE} {@code {userId, status}} to every session sharing a guild with the user, once per session
     * however many guilds they share. The event's {@code guildIds} are not passed on: they would tell the user's other
     * guilds to people who share only one.
     */
    private void onPresence(String payload) {
        JsonNode event = read(payload);
        if (event == null) {
            return;
        }
        long userId = id(event, "userId");
        String status = event.path("status").asString("");
        if (userId == 0 || !(status.equals("online") || status.equals("offline"))) {
            log.warn("realtime skipped a presence event without a user or status");
            return;
        }
        Set<RealtimeSession> sessions = new LinkedHashSet<>();
        for (JsonNode guild : event.path("guildIds")) {
            long guildId = guild.isString() ? id(guild.stringValue()) : 0;
            if (guildId != 0) {
                sessions.addAll(registry.ofGuild(guildId));
            }
        }
        if (sessions.isEmpty()) {
            return;
        }
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("userId", Long.toString(userId));
        d.put("status", status);
        send(sessions, frames.dispatch("PRESENCE_UPDATE", d));
    }

    public void onGuildEvent(String eventType, String payload) {
        JsonNode event = read(payload);
        if (event == null) {
            return;
        }
        long guildId = id(event, "guildId");
        if (guildId == 0) {
            log.warn("realtime skipped guild event without a guild eventType={}", eventType);
            return;
        }
        switch (eventType == null ? "" : eventType) {
            case "GuildCreated" -> joined(id(event.path("guild"), "ownerId"), guildId);
            case "GuildUpdated", "OwnershipTransferred" -> forward(guildId, "GUILD_UPDATE", event.path("guild"));
            case "GuildDeleted" -> deleted(guildId);
            case "ChannelCreated" -> forward(guildId, "CHANNEL_CREATE", event.path("channel"));
            case "ChannelUpdated" -> forward(guildId, "CHANNEL_UPDATE", event.path("channel"));
            case "ChannelDeleted" -> {
                Map<String, Object> d = new LinkedHashMap<>();
                d.put("guildId", Long.toString(guildId));
                d.put("channelId", event.path("channelId").asString(null));
                broadcast(guildId, frames.dispatch("CHANNEL_DELETE", d));
            }
            case "MemberAdded" -> {
                long userId = id(event, "userId");
                Map<String, Object> d = new LinkedHashMap<>();
                d.put("guildId", Long.toString(guildId));
                d.put("userId", Long.toString(userId));
                d.put("joinedAt", event.path("joinedAt").asString(null));
                d.put("owner", false);
                broadcast(guildId, frames.dispatch("GUILD_MEMBER_ADD", d)); // the others, before the user is in
                joined(userId, guildId);
            }
            case "MemberRemoved" -> removed(id(event, "userId"), guildId, event.path("reason").asString("LEFT"));
            default -> log.debug("realtime skipped guild event eventType={}", eventType);
        }
    }

    /** {@code GUILD_CREATE} to the user's sessions here, with the guild as {@code GET /guilds/{id}} returns it. */
    private void joined(long userId, long guildId) {
        if (userId == 0 || registry.ofUser(userId).isEmpty()) {
            return;
        }
        GuildView guild;
        try {
            guild = getGuild.handle(new GetGuildUseCase.Query(userId, guildId)).guild();
        } catch (GuildAccessDeniedException e) {
            return; // no longer a member: the removal follows on the same partition
        } catch (RuntimeException e) {
            log.warn("realtime could not read a joined guild userId={} guildId={}", userId, guildId, e);
            return;
        }
        List<RealtimeSession> added = registry.addGuild(userId, guildId);
        if (!added.isEmpty()) {
            send(added, frames.dispatch("GUILD_CREATE", GuildResponse.from(guild)));
        }
    }

    private void removed(long userId, long guildId, String reason) {
        List<RealtimeSession> removed = registry.removeGuild(userId, guildId);
        if (!removed.isEmpty()) {
            send(removed, frames.dispatch("GUILD_DELETE", guildDelete(guildId, reason)));
        }
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("guildId", Long.toString(guildId));
        d.put("userId", Long.toString(userId));
        broadcast(guildId, frames.dispatch("GUILD_MEMBER_REMOVE", d));
    }

    private void deleted(long guildId) {
        List<RealtimeSession> dropped = registry.dropGuild(guildId);
        if (!dropped.isEmpty()) {
            send(dropped, frames.dispatch("GUILD_DELETE", guildDelete(guildId, "DELETED")));
        }
    }

    private void forward(long guildId, String type, JsonNode d) {
        if (!d.isObject()) {
            log.warn("realtime skipped {} without its body guildId={}", type, guildId);
            return;
        }
        broadcast(guildId, frames.dispatch(type, json.writeValueAsString(d)));
    }

    private void broadcast(long guildId, String frame) {
        send(registry.ofGuild(guildId), frame);
    }

    private static void send(Collection<RealtimeSession> sessions, String frame) {
        for (RealtimeSession session : sessions) {
            session.send(frame);
        }
    }

    private static Map<String, Object> guildDelete(long guildId, String reason) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("guildId", Long.toString(guildId));
        d.put("reason", reason);
        return d;
    }

    private JsonNode read(String payload) {
        try {
            JsonNode node = payload == null ? null : json.readTree(payload);
            if (node != null && node.isObject()) {
                return node;
            }
        } catch (JacksonException e) {
            // logged below
        }
        log.warn("realtime skipped an event that is not a JSON object");
        return null;
    }

    /** Ids travel as strings; 0 when absent or not a number. */
    private static long id(JsonNode node, String field) {
        return id(node.path(field).asString(""));
    }

    private static long id(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
