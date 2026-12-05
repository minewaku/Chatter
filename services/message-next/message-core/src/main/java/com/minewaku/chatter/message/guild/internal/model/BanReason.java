package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.text.PerceivedText;

/**
 * Why a user was banned, as the owner wrote it: at most 512 user-perceived characters after trimming, no control
 * characters. Use {@link #ofNullable} for the optional field: absent or blank means no reason.
 */
public record BanReason(String value) {

    public static final String FIELD = "reason";
    public static final int MAX_LENGTH = 512;
    private static final String LENGTH_MESSAGE = "Ban reason must be at most 512 characters.";

    public BanReason {
        if (value == null) {
            throw new InvalidValueException(FIELD, "ban_reason_blank", "Ban reason must not be empty.");
        }
        if (value.length() > PerceivedText.rawLimit(MAX_LENGTH)) {
            throw new InvalidValueException(FIELD, "ban_reason_length", LENGTH_MESSAGE);
        }
        String trimmed = value.strip();
        if (trimmed.isEmpty()) {
            throw new InvalidValueException(FIELD, "ban_reason_blank", "Ban reason must not be empty.");
        }
        if (PerceivedText.hasControlCharacters(trimmed)) {
            throw new InvalidValueException(
                    FIELD, "ban_reason_control_characters", "Ban reason must not contain control characters.");
        }
        if (PerceivedText.count(trimmed) > MAX_LENGTH) {
            throw new InvalidValueException(FIELD, "ban_reason_length", LENGTH_MESSAGE);
        }
        value = trimmed;
    }

    /** Null for null or blank input. */
    public static BanReason ofNullable(String raw) {
        return raw == null || raw.isBlank() ? null : new BanReason(raw);
    }
}
