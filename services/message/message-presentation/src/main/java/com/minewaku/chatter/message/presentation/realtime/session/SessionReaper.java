package com.minewaku.chatter.message.presentation.realtime.session;

import com.minewaku.chatter.message.presentation.realtime.RealtimeProperties;
import com.minewaku.chatter.message.presentation.realtime.socket.CloseCodes;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Closes sessions that never identified ({@code 4001}) and identified ones whose heartbeat stopped ({@code 4003}).
 * Runs on every instance, each over its own sessions. {@code spring.task.scheduling.pool.size} leaves a thread for it
 * while a slow maintenance job runs.
 */
@Component
@RequiredArgsConstructor
public class SessionReaper {

    private final SessionRegistry registry;
    private final RealtimeProperties properties;
    private final Clock clock;

    /** One pass over the open sessions. */
    @Scheduled(
            fixedDelayString = "${message.realtime.reap-interval:PT5S}",
            initialDelayString = "${message.realtime.reap-interval:PT5S}")
    public void reap() {
        Instant now = clock.instant();
        Instant identifyDeadline = now.minus(properties.identifyTimeout());
        Instant heartbeatDeadline = now.minus(properties.heartbeatTimeout());
        for (RealtimeSession session : registry.all()) {
            if (session.isReady()) {
                if (session.lastHeartbeatAt().isBefore(heartbeatDeadline)) {
                    session.close(CloseCodes.HEARTBEAT_TIMEOUT);
                }
            } else if (!session.isIdentified() && session.connectedAt().isBefore(identifyDeadline)) {
                session.close(CloseCodes.NOT_IDENTIFIED);
            }
        }
    }
}
