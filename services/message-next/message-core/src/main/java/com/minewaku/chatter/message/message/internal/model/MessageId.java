package com.minewaku.chatter.message.message.internal.model;

/**
 * The identity of one message. Ids come from a time-ordered generator, so comparing two of them tells which message
 * was sent later; history paging is built on that order. Always positive.
 */
public record MessageId(long value) implements Comparable<MessageId> {

    public MessageId {
        if (value <= 0) {
            throw new IllegalArgumentException("message id must be positive");
        }
    }

    public static MessageId of(long value) {
        return new MessageId(value);
    }

    /** True when this message was sent after {@code other}. */
    public boolean isNewerThan(MessageId other) {
        return compareTo(other) > 0;
    }

    @Override
    public int compareTo(MessageId other) {
        return Long.compare(value, other.value);
    }
}
