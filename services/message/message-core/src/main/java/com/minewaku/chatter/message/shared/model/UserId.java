package com.minewaku.chatter.message.shared.model;

/** The account id carried by the access token. Always positive. */
public record UserId(long value) {

    public UserId {
        if (value <= 0) {
            throw new IllegalArgumentException("user id must be positive");
        }
    }

    public static UserId of(long value) {
        return new UserId(value);
    }
}
