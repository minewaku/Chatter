package com.minewaku.chatter.message.presentation.realtime.socket;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * The realtime socket at {@code /api/v1/ws}. The path is public in {@code message.security.public-endpoints}: the
 * handshake carries no token, the client sends it in {@code IDENTIFY}. Any origin is accepted here: the
 * gateway has already checked it, and without the pattern Spring would accept same-origin handshakes only.
 */
@Configuration
@EnableWebSocket
public class RealtimeSocketConfiguration implements WebSocketConfigurer {

    public static final String PATH = "/api/v1/ws";

    private final RealtimeSocketHandler handler;

    RealtimeSocketConfiguration(RealtimeSocketHandler handler) {
        this.handler = handler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, PATH).setAllowedOriginPatterns("*");
    }
}
