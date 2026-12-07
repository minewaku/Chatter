package com.minewaku.chatter.message.presentation.realtime.session;

import com.minewaku.chatter.message.presentation.realtime.RealtimeProperties;
import com.minewaku.chatter.message.presentation.realtime.socket.CloseCodes;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Closes sessions that never identified ({@code 4001}) and identified ones whose heartbeat stopped ({@code 4003}).
 * Runs on its own thread, so a slow maintenance job on the shared scheduler never delays it.
 */
@Component
public class SessionReaper implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(SessionReaper.class);

    private final SessionRegistry registry;
    private final RealtimeProperties properties;
    private final Clock clock;
    private volatile ScheduledExecutorService executor;

    SessionReaper(SessionRegistry registry, RealtimeProperties properties, Clock clock) {
        this.registry = registry;
        this.properties = properties;
        this.clock = clock;
    }

    /** One pass over the open sessions. */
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

    @Override
    public void start() {
        long interval = properties.reapInterval().toMillis();
        executor = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform()
                .name("realtime-reaper")
                .daemon(true)
                .factory());
        executor.scheduleWithFixedDelay(
                () -> {
                    try {
                        reap();
                    } catch (RuntimeException e) {
                        log.error("realtime reap failed", e);
                    }
                },
                interval,
                interval,
                TimeUnit.MILLISECONDS);
    }

    @Override
    public void stop() {
        ScheduledExecutorService running = executor;
        if (running != null) {
            running.shutdownNow();
            executor = null;
        }
    }

    @Override
    public boolean isRunning() {
        return executor != null;
    }
}
