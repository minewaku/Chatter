package com.minewaku.chatter.message.infrastructure.integration.attachment;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Attachment settings ({@code message.attachments.*}); see spec 015 research R10 for the defaults.
 *
 * @param maxBytes the largest file accepted
 * @param ticketLifetime how long an upload ticket works
 * @param uploadedLifetime how long a completed upload waits to be sent
 * @param grace slack after an expiry, and how long a claimed or releasing row waits before it is checked
 * @param inspectBytes how many first bytes of a file are read at completion
 * @param sweep how the background jobs run
 */
@ConfigurationProperties("message.attachments")
public record AttachmentProperties(
        long maxBytes,
        Duration ticketLifetime,
        Duration uploadedLifetime,
        Duration grace,
        int inspectBytes,
        Sweep sweep) {

    public AttachmentProperties {
        maxBytes = maxBytes <= 0 ? 25L * 1024 * 1024 : maxBytes;
        ticketLifetime = ticketLifetime == null ? Duration.ofMinutes(15) : ticketLifetime;
        uploadedLifetime = uploadedLifetime == null ? Duration.ofHours(6) : uploadedLifetime;
        grace = grace == null ? Duration.ofMinutes(10) : grace;
        inspectBytes = inspectBytes <= 0 ? 64 * 1024 : inspectBytes;
        sweep = sweep == null ? new Sweep(0, null) : sweep;
    }

    /** {@code batchSize}: rows handled per run. {@code retryDelay}: wait after a failed row. */
    public record Sweep(int batchSize, Duration retryDelay) {

        public Sweep {
            batchSize = batchSize <= 0 ? 100 : batchSize;
            retryDelay = retryDelay == null ? Duration.ofMinutes(5) : retryDelay;
        }
    }
}
