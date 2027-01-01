package com.minewaku.chatter.message.presentation.realtime.socket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.guild.api.query.ListMyGuildsUseCase;
import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.presentation.realtime.RealtimeProperties;
import com.minewaku.chatter.message.presentation.realtime.presence.PresenceTracker;
import com.minewaku.chatter.message.presentation.realtime.session.SessionReaper;
import com.minewaku.chatter.message.presentation.realtime.session.SessionRegistry;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** The realtime protocol over a real socket (research R16, "Frames"). */
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {
            "message.realtime.identify-timeout=PT1S",
            "message.realtime.heartbeat-timeout=PT1S",
            "message.realtime.reap-interval=PT0.2S"
        })
class RealtimeSocketTest {

    private static final Instant T0 = Instant.parse("2026-12-06T10:00:00Z");

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EnableScheduling
    @EnableWebSecurity
    @EnableConfigurationProperties(RealtimeProperties.class)
    @Import({
        RealtimeSocketConfiguration.class,
        RealtimeSocketHandler.class,
        FrameCodec.class,
        SessionRegistry.class,
        SessionReaper.class
    })
    static class App {

        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        @Bean
        SecurityFilterChain permitAll(HttpSecurity http) throws Exception {
            return http.authorizeHttpRequests(a -> a.anyRequest().permitAll()).build();
        }
    }

    @LocalServerPort
    int port;

    @Autowired
    SessionRegistry registry;

    @MockitoBean
    JwtDecoder tokens;

    @MockitoBean
    ListMyGuildsUseCase myGuilds;

    @MockitoBean
    PresenceTracker presence;

    private Client client;

    @BeforeEach
    void tokens() {
        when(tokens.decode("good")).thenReturn(jwt("7"));
        when(tokens.decode("not-a-user")).thenReturn(jwt("abc"));
        when(tokens.decode("bad")).thenThrow(new BadJwtException("bad"));
        when(myGuilds.handle(any()))
                .thenReturn(new ListMyGuildsUseCase.Result(List.of(guild(102), guild(101))));
    }

    @AfterEach
    void close() throws Exception {
        if (client != null) {
            client.session.close();
        }
        // the server closes its side a little later; a session left over would call the next test's mocks
        await().atMost(Duration.ofSeconds(5)).until(() -> registry.all().isEmpty());
    }

    @Test
    void helloIdentifyReadyAndHeartbeat() throws Exception {
        client = connect();
        assertThat(client.next()).isEqualTo("{\"op\":\"HELLO\",\"d\":{\"heartbeatInterval\":30000}}");

        client.send("{\"op\":\"IDENTIFY\",\"d\":{\"token\":\"good\"}}");
        assertThat(client.next())
                .isEqualTo("{\"op\":\"READY\",\"d\":{\"userId\":\"7\",\"guildIds\":[\"101\",\"102\"]}}");
        assertThat(registry.ofGuild(101)).hasSize(1);

        client.send("{\"op\":\"HEARTBEAT\",\"d\":{}}");
        assertThat(client.next()).isEqualTo("{\"op\":\"HEARTBEAT_ACK\",\"d\":{}}");
        verify(presence, timeout(5000).times(2)).alive(any()); // at READY and at the heartbeat
    }

    /** The gateway judges the origin and forwards it, so the handshake must not refuse a browser's {@code Origin}. */
    @Test
    void aHandshakeFromAnotherOriginIsAccepted() throws Exception {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.setOrigin("https://app.example.com");
        WebSocketSession session = new StandardWebSocketClient()
                .execute(new TextWebSocketHandler(), headers, URI.create("ws://localhost:" + port + "/api/v1/ws"))
                .get(5, TimeUnit.SECONDS);
        assertThat(session.isOpen()).isTrue();
        session.close();
    }

    @Test
    void aReadySessionThatClosesReleasesItsPresence() throws Exception {
        client = connect();
        client.next();
        client.send("{\"op\":\"IDENTIFY\",\"d\":{\"token\":\"good\"}}");
        client.next();
        client.session.close();
        client = null;
        verify(presence, timeout(5000)).gone(eq(7L), any());
    }

    @Test
    void aSessionThatNeverIdentifiedHasNoPresence() throws Exception {
        client = connect();
        client.next();
        client.send("{\"op\":\"IDENTIFY\",\"d\":{\"token\":\"bad\"}}");
        assertThat(client.closeCode()).isEqualTo(4002);
        Thread.sleep(200);
        verify(presence, never()).alive(any());
        verify(presence, never()).gone(eq(0L), any()); // 0: no user; the session before this one may still report 7
    }

    @Test
    void anInvalidTokenCloses4002() throws Exception {
        client = connect();
        client.next();
        client.send("{\"op\":\"IDENTIFY\",\"d\":{\"token\":\"bad\"}}");
        assertThat(client.closeCode()).isEqualTo(4002);
    }

    @Test
    void aTokenWithoutANumericSubjectCloses4002() throws Exception {
        client = connect();
        client.next();
        client.send("{\"op\":\"IDENTIFY\",\"d\":{\"token\":\"not-a-user\"}}");
        assertThat(client.closeCode()).isEqualTo(4002);
    }

    @Test
    void aFrameBeforeIdentifyCloses4001() throws Exception {
        client = connect();
        client.next();
        client.send("{\"op\":\"HEARTBEAT\",\"d\":{}}");
        assertThat(client.closeCode()).isEqualTo(4001);
    }

    @Test
    void notIdentifyingInTimeCloses4001() throws Exception {
        client = connect();
        assertThat(client.closeCode()).isEqualTo(4001);
    }

    @Test
    void aMalformedFrameCloses4004() throws Exception {
        client = connect();
        client.next();
        client.send("{\"op\":\"SUBSCRIBE\"}");
        assertThat(client.closeCode()).isEqualTo(4004);
    }

    @Test
    void identifyingTwiceCloses4004() throws Exception {
        client = connect();
        client.next();
        client.send("{\"op\":\"IDENTIFY\",\"d\":{\"token\":\"good\"}}");
        client.next();
        client.send("{\"op\":\"IDENTIFY\",\"d\":{\"token\":\"good\"}}");
        assertThat(client.closeCode()).isEqualTo(4004);
    }

    @Test
    void noHeartbeatCloses4003AndForgetsTheSession() throws Exception {
        client = connect();
        client.next();
        client.send("{\"op\":\"IDENTIFY\",\"d\":{\"token\":\"good\"}}");
        client.next();
        assertThat(client.closeCode()).isEqualTo(4003);
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            assertThat(registry.ofUser(7)).isEmpty();
            assertThat(registry.ofGuild(101)).isEmpty();
        });
    }

    private Client connect() throws Exception {
        Client handler = new Client();
        handler.session = new StandardWebSocketClient()
                .execute(handler, null, URI.create("ws://localhost:" + port + RealtimeSocketConfiguration.PATH))
                .get(5, TimeUnit.SECONDS);
        return handler;
    }

    private static Jwt jwt(String subject) {
        return Jwt.withTokenValue("t").header("alg", "RS256").subject(subject).build();
    }

    private static GuildView guild(long id) {
        return new GuildView(id, 7, "Guild", "", null, T0, List.of());
    }

    static final class Client extends TextWebSocketHandler {

        final BlockingQueue<String> received = new LinkedBlockingQueue<>();
        final CompletableFuture<CloseStatus> closed = new CompletableFuture<>();
        WebSocketSession session;

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            received.add(message.getPayload());
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
            closed.complete(status);
        }

        void send(String text) throws Exception {
            session.sendMessage(new TextMessage(text));
        }

        String next() throws InterruptedException {
            String frame = received.poll(5, TimeUnit.SECONDS);
            assertThat(frame).as("a frame within 5 s").isNotNull();
            return frame;
        }

        int closeCode() throws Exception {
            return closed.get(5, TimeUnit.SECONDS).getCode();
        }
    }
}
