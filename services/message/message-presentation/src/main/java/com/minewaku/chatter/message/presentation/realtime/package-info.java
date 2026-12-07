/**
 * Realtime delivery (spec 015 research R16): one plain WebSocket per client at {@code /api/v1/ws}, JSON frames
 * {@code {"op", "t", "d"}}. {@code socket} speaks the protocol, {@code session} keeps which session receives which
 * guild. The server, not the client, decides what a session receives: every event of every guild its user is a member
 * of.
 */
package com.minewaku.chatter.message.presentation.realtime;
