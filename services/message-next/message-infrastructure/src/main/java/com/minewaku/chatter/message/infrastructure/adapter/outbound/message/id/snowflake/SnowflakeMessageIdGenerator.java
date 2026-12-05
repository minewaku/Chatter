package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.id.snowflake;

import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.port.MessageIdGenerator;
import com.minewaku.chatter.message.shared.port.LongIdGenerator;
import java.time.Clock;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Time-ordered message ids (see {@link SnowflakeIds}). Two instances must never share a worker id
 * ({@code message.ids.worker-id}, 0 to 1023), otherwise they can hand out the same id in the same millisecond. Up to
 * 4096 ids per millisecond; past that the next call waits for the next millisecond. A clock that steps back waits until
 * it has caught up again, so ids never go backwards. Guild and channel ids come from this same instance
 * ({@link LongIdGenerator}): a second generator with the same worker id could hand out an id already used.
 */
@Component
public class SnowflakeMessageIdGenerator implements MessageIdGenerator, LongIdGenerator {

    private final Clock clock;
    private final long worker;
    private long lastMillis = -1;
    private long sequence;

    SnowflakeMessageIdGenerator(Clock clock, @Value("${message.ids.worker-id:0}") long worker) {
        if (worker < 0 || worker > SnowflakeIds.MAX_WORKER) {
            throw new IllegalArgumentException(
                    "message.ids.worker-id must be between 0 and " + SnowflakeIds.MAX_WORKER);
        }
        this.clock = clock;
        this.worker = worker;
    }

    @Override
    public synchronized MessageId next() {
        long now = millisSinceEpoch();
        while (now < lastMillis) { // the clock stepped back
            Thread.onSpinWait();
            now = millisSinceEpoch();
        }
        if (now == lastMillis) {
            sequence = (sequence + 1) & SnowflakeIds.MAX_SEQUENCE;
            if (sequence == 0) { // this millisecond is used up
                while (now <= lastMillis) {
                    Thread.onSpinWait();
                    now = millisSinceEpoch();
                }
            }
        } else {
            sequence = 0;
        }
        lastMillis = now;
        return MessageId.of(SnowflakeIds.compose(now, worker, sequence));
    }

    @Override
    public long nextLong() {
        return next().value();
    }

    @Override
    public Instant timeOf(MessageId id) {
        return SnowflakeIds.instantOf(id.value());
    }

    private long millisSinceEpoch() {
        return clock.millis() - SnowflakeIds.EPOCH.toEpochMilli();
    }
}
