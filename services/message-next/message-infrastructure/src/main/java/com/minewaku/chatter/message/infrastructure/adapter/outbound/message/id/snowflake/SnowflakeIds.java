package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.id.snowflake;

import java.time.Instant;

/**
 * The layout of a message id: 41 bits of milliseconds since {@link #EPOCH}, 10 bits of worker id, 12 bits of sequence.
 * The sign bit stays 0 until the year 2095. Anything that needs the time of a message reads it from its id here.
 */
public final class SnowflakeIds {

    /** 2026-01-01T00:00:00Z. */
    public static final Instant EPOCH = Instant.parse("2026-01-01T00:00:00Z");

    static final int WORKER_BITS = 10;
    static final int SEQUENCE_BITS = 12;
    static final long MAX_WORKER = (1L << WORKER_BITS) - 1;
    static final long MAX_SEQUENCE = (1L << SEQUENCE_BITS) - 1;
    static final int TIME_SHIFT = WORKER_BITS + SEQUENCE_BITS;

    private SnowflakeIds() {}

    /** The moment the message with this id was sent, to the millisecond. */
    public static Instant instantOf(long id) {
        return EPOCH.plusMillis(id >>> TIME_SHIFT);
    }

    static long compose(long millisSinceEpoch, long worker, long sequence) {
        return (millisSinceEpoch << TIME_SHIFT) | (worker << SEQUENCE_BITS) | sequence;
    }
}
