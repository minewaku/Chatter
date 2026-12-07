package com.minewaku.chatter.message.presentation.realtime.socket;

import org.springframework.web.socket.CloseStatus;

/** The close codes of the realtime protocol (research R16). */
public final class CloseCodes {

    /** Not identified in time, or a frame other than {@code IDENTIFY} before it. */
    public static final CloseStatus NOT_IDENTIFIED = new CloseStatus(4001, "not identified");

    public static final CloseStatus INVALID_TOKEN = new CloseStatus(4002, "invalid token");

    public static final CloseStatus HEARTBEAT_TIMEOUT = new CloseStatus(4003, "no heartbeat");

    public static final CloseStatus MALFORMED_FRAME = new CloseStatus(4004, "malformed frame");

    /** The send buffer filled up or a send took too long: the client reads too slowly. */
    public static final CloseStatus TOO_SLOW = new CloseStatus(4005, "reading too slowly");

    private CloseCodes() {}
}
