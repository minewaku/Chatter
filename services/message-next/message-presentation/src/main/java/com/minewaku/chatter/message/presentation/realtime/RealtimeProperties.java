package com.minewaku.chatter.message.presentation.realtime;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * Timings and limits of the realtime socket (spec 015 research R16). {@code maxFrameSize} bounds what a client may send;
 * {@code sendBufferLimit} and {@code sendTimeLimit} bound what the server holds for a client that reads too slowly.
 * {@code topicCheckInterval} is how often the event feed looks for partitions or topics that appeared since it started.
 */
@ConfigurationProperties("message.realtime")
public record RealtimeProperties(
        Duration heartbeatInterval,
        Duration identifyTimeout,
        Duration heartbeatTimeout,
        Duration sendTimeLimit,
        DataSize sendBufferLimit,
        DataSize maxFrameSize,
        Duration reapInterval,
        Duration topicCheckInterval) {

    public RealtimeProperties {
        heartbeatInterval = heartbeatInterval == null ? Duration.ofSeconds(30) : heartbeatInterval;
        identifyTimeout = identifyTimeout == null ? Duration.ofSeconds(10) : identifyTimeout;
        heartbeatTimeout = heartbeatTimeout == null ? Duration.ofSeconds(60) : heartbeatTimeout;
        sendTimeLimit = sendTimeLimit == null ? Duration.ofSeconds(10) : sendTimeLimit;
        sendBufferLimit = sendBufferLimit == null ? DataSize.ofKilobytes(512) : sendBufferLimit;
        maxFrameSize = maxFrameSize == null ? DataSize.ofKilobytes(16) : maxFrameSize;
        reapInterval = reapInterval == null ? Duration.ofSeconds(5) : reapInterval;
        topicCheckInterval = topicCheckInterval == null ? Duration.ofMinutes(1) : topicCheckInterval;
    }
}
