package com.minewaku.chatter.message.infrastructure.integration.guild;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * Guild icon settings ({@code message.guild-icons.*}, research R18). The defaults are profile's avatar values: JPEG,
 * PNG or WebP, at most 10 MB and 1024 pixels a side, tickets of 5 minutes and 10 minutes of grace.
 */
@ConfigurationProperties("message.guild-icons")
public record GuildIconProperties(
        DataSize maxBytes,
        Integer maxDimension,
        List<String> allowedFormats,
        Duration ticketLifetime,
        Duration grace,
        DataSize inspectBytes,
        Sweep sweep) {

    public GuildIconProperties {
        maxBytes = maxBytes == null ? DataSize.ofMegabytes(10) : maxBytes;
        maxDimension = maxDimension == null ? 1024 : maxDimension;
        allowedFormats =
                allowedFormats == null || allowedFormats.isEmpty() ? List.of("jpg", "png", "webp") : allowedFormats;
        ticketLifetime = ticketLifetime == null ? Duration.ofMinutes(5) : ticketLifetime;
        grace = grace == null ? Duration.ofMinutes(10) : grace;
        inspectBytes = inspectBytes == null ? DataSize.ofKilobytes(512) : inspectBytes;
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
