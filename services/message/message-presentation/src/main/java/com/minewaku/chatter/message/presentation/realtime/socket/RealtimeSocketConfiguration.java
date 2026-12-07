package com.minewaku.chatter.message.presentation.realtime.socket;

import com.minewaku.chatter.message.guild.api.query.ListMyGuildsUseCase;
import com.minewaku.chatter.message.presentation.realtime.RealtimeProperties;
import com.minewaku.chatter.message.presentation.realtime.presence.PresenceTracker;
import com.minewaku.chatter.message.presentation.realtime.session.SessionRegistry;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import tools.jackson.databind.ObjectMapper;

/**
 * The realtime socket at {@code /api/v1/ws}. The path is public in {@code message.security.public-endpoints}: the
 * handshake carries no token, the client sends it in {@code IDENTIFY}. Origins are not checked again here: the gateway
 * checks them and forwards the handshake without its {@code Origin}; a direct call still passes the CORS check of
 * {@code message.security.cors.allowed-origins} first.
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

    @Configuration
    static class Beans {

        @Bean
        Frames realtimeFrames(ObjectMapper json) {
            return new Frames(json);
        }

        @Bean
        RealtimeSocketHandler realtimeSocketHandler(
                SessionRegistry registry,
                Frames frames,
                JwtDecoder tokens,
                ListMyGuildsUseCase myGuilds,
                PresenceTracker presence,
                RealtimeProperties properties,
                Clock clock) {
            return new RealtimeSocketHandler(registry, frames, tokens, myGuilds, presence, properties, clock);
        }
    }
}
