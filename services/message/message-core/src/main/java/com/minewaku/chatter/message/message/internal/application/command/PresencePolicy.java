package com.minewaku.chatter.message.message.internal.application.command;

import java.time.Duration;

/**
 * Presence and typing timings. {@code sessionLifetime} is how long a session counts as live after its last heartbeat;
 * it must exceed the heartbeat interval. {@code typingInterval} is the least time between two announcements of one
 * user typing in one channel. {@code sweepBatchSize} bounds one sweep run.
 */
public record PresencePolicy(Duration sessionLifetime, Duration typingInterval, int sweepBatchSize) {

    public PresencePolicy {
        if (sessionLifetime == null || sessionLifetime.isNegative() || sessionLifetime.isZero()) {
            throw new IllegalArgumentException("session lifetime must be positive");
        }
        if (typingInterval == null || typingInterval.isNegative() || typingInterval.isZero()) {
            throw new IllegalArgumentException("typing interval must be positive");
        }
        if (sweepBatchSize <= 0) {
            throw new IllegalArgumentException("sweep batch size must be positive");
        }
    }
}
