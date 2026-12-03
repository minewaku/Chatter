package com.minewaku.chatter.message.shared.model;

/** The identity of one guild. Always positive. */
public record GuildId(long value) {

    public GuildId {
        if (value <= 0) {
            throw new IllegalArgumentException("guild id must be positive");
        }
    }

    public static GuildId of(long value) {
        return new GuildId(value);
    }
}
