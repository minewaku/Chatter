package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.write.scylla;

import com.minewaku.chatter.message.infrastructure.adapter.outbound.message.id.snowflake.SnowflakeIds;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import java.time.Duration;
import java.time.Instant;

/**
 * A channel's messages are split into partitions of {@link #SPAN} each, so a busy channel never grows one partition
 * without bound. The bucket is the number of whole spans since the Unix epoch, in UTC, taken from the time inside the
 * message id: the same id always lands in the same bucket, whatever the server's time zone.
 */
final class MessageBuckets {

    static final Duration SPAN = Duration.ofDays(10);

    private MessageBuckets() {}

    static int of(MessageId id) {
        return of(SnowflakeIds.instantOf(id.value()));
    }

    static int of(Instant instant) {
        return Math.toIntExact(Math.floorDiv(instant.toEpochMilli(), SPAN.toMillis()));
    }
}
