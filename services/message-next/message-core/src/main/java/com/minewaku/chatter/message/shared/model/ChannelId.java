package com.minewaku.chatter.message.shared.model;

/** The identity of one channel. Always positive. Messages refer to their channel by this id only. */
public record ChannelId(long value) {

    public ChannelId {
        if (value <= 0) {
            throw new IllegalArgumentException("channel id must be positive");
        }
    }

    public static ChannelId of(long value) {
        return new ChannelId(value);
    }
}
