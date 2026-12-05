package com.minewaku.chatter.message.presentation.realtime.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.message.presentation.realtime.socket.CloseCodes;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketSession;

class RealtimeSessionTest {

    @Test
    void aClientThatReadsTooSlowlyIsClosedWith4005() throws Exception {
        WebSocketSession socket = mock(WebSocketSession.class);
        when(socket.getId()).thenReturn("s1");
        when(socket.isOpen()).thenReturn(true);
        CountDownLatch sending = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(invocation -> {
                    sending.countDown();
                    release.await(5, TimeUnit.SECONDS); // the client does not read
                    return null;
                })
                .when(socket)
                .sendMessage(any());
        RealtimeSession session = new RealtimeSession(socket, 10_000, 100, Instant.EPOCH);

        Thread stuck = Thread.ofPlatform().start(() -> session.send("{\"op\":\"HELLO\"}"));
        assertThat(sending.await(5, TimeUnit.SECONDS)).isTrue();
        session.send("x".repeat(200)); // buffered behind the stuck send, over the limit

        verify(socket, timeout(1000)).close(CloseCodes.TOO_SLOW);
        release.countDown();
        stuck.join();
    }
}
