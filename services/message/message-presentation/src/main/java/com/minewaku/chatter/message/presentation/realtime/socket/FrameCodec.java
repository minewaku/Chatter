package com.minewaku.chatter.message.presentation.realtime.socket;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Reads and writes frames {@code {"op": "...", "t": "...", "d": {...}}}; {@code t} is set on {@code DISPATCH} only and
 * ids are strings. A dispatch payload arrives already serialized, from Kafka, and is inserted as is, so each event is
 * serialized once whatever the number of sessions it goes to.
 */
@Component
public class FrameCodec {

    /** The ops a client may send. */
    public enum ClientOp {
        IDENTIFY,
        HEARTBEAT
    }

    /** A frame a client sent; {@code token} is set for {@code IDENTIFY} only. */
    public record ClientFrame(ClientOp op, String token) {}

    static final String HEARTBEAT_ACK = "{\"op\":\"HEARTBEAT_ACK\",\"d\":{}}";

    private final ObjectMapper json;

    public FrameCodec(ObjectMapper json) {
        this.json = json;
    }

    /** Empty when the text is not a frame a client may send; the caller closes with {@code 4004}. */
    public Optional<ClientFrame> read(String text) {
        JsonNode frame;
        try {
            frame = json.readTree(text);
        } catch (JacksonException e) {
            return Optional.empty();
        }
        if (frame == null || !frame.isObject() || !frame.path("op").isString()) {
            return Optional.empty();
        }
        return switch (frame.path("op").stringValue()) {
            case "HEARTBEAT" -> Optional.of(new ClientFrame(ClientOp.HEARTBEAT, null));
            case "IDENTIFY" -> {
                JsonNode token = frame.path("d").path("token");
                yield token.isString() && !token.stringValue().isBlank()
                        ? Optional.of(new ClientFrame(ClientOp.IDENTIFY, token.stringValue()))
                        : Optional.empty();
            }
            default -> Optional.empty();
        };
    }

    public String hello(long heartbeatIntervalMillis) {
        return write("HELLO", Map.of("heartbeatInterval", heartbeatIntervalMillis));
    }

    public String ready(long userId, Collection<Long> guildIds) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("userId", Long.toString(userId));
        d.put("guildIds", guildIds.stream().map(String::valueOf).toList());
        return write("READY", d);
    }

    public String heartbeatAck() {
        return HEARTBEAT_ACK;
    }

    /** {@code type} is one of the event names of R16, never client input; {@code payload} is a JSON object. */
    public String dispatch(String type, String payload) {
        return "{\"op\":\"DISPATCH\",\"t\":\"" + type + "\",\"d\":" + payload + "}";
    }

    /** A dispatch whose payload is built here rather than taken from Kafka. */
    public String dispatch(String type, Object payload) {
        return dispatch(type, json.writeValueAsString(payload));
    }

    private String write(String op, Object d) {
        Map<String, Object> frame = new LinkedHashMap<>();
        frame.put("op", op);
        frame.put("d", d);
        return json.writeValueAsString(frame);
    }
}
