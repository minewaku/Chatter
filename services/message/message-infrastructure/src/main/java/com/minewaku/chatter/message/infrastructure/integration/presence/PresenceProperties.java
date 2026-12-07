package com.minewaku.chatter.message.infrastructure.integration.presence;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Presence and typing settings ({@code message.presence.*}).
 *
 * @param sessionLifetime how long a session counts as live after its last heartbeat; longer than the heartbeat timeout
 * @param typingInterval the least time between two announcements of one user typing in one channel
 * @param sweepInterval how often expired sessions are looked for
 * @param sweepBatchSize sessions handled per sweep run
 */
@ConfigurationProperties("message.presence")
public record PresenceProperties(
        Duration sessionLifetime, Duration typingInterval, Duration sweepInterval, int sweepBatchSize) {

    public PresenceProperties {
        sessionLifetime = sessionLifetime == null ? Duration.ofSeconds(90) : sessionLifetime;
        typingInterval = typingInterval == null ? Duration.ofSeconds(5) : typingInterval;
        sweepInterval = sweepInterval == null ? Duration.ofSeconds(15) : sweepInterval;
        sweepBatchSize = sweepBatchSize <= 0 ? 500 : sweepBatchSize;
    }
}
