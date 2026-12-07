package com.minewaku.chatter.message.message.internal.model;

import com.minewaku.chatter.message.shared.exception.InvalidValueException;

/** The client's id for one send: 1 to 64 visible ASCII characters. The same nonce means the same message. */
public record SendNonce(String value) {

    public static final String FIELD = "nonce";
    public static final int MAX_LENGTH = 64;

    public SendNonce {
        if (value == null
                || value.isEmpty()
                || value.length() > MAX_LENGTH
                || !value.chars().allMatch(c -> c > 0x20 && c < 0x7F)) {
            throw new InvalidValueException(
                    FIELD, "nonce_invalid", "Nonce must be 1 to 64 visible ASCII characters.");
        }
    }

    public static SendNonce of(String raw) {
        return new SendNonce(raw);
    }
}
