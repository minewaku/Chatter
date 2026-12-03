package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.text.PerceivedText;

/** A channel name: 1 to 100 user-perceived characters after trimming, no control characters. */
public record ChannelName(String value) {

    public static final String FIELD = "name";
    public static final int MAX_LENGTH = 100;
    private static final String LENGTH_MESSAGE = "Channel name must be 1 to 100 characters.";

    public ChannelName {
        if (value == null) {
            throw new InvalidValueException(FIELD, "channel_name_blank", LENGTH_MESSAGE);
        }
        if (value.length() > PerceivedText.rawLimit(MAX_LENGTH)) {
            throw new InvalidValueException(FIELD, "channel_name_length", LENGTH_MESSAGE);
        }
        String trimmed = value.strip();
        if (trimmed.isEmpty()) {
            throw new InvalidValueException(FIELD, "channel_name_blank", LENGTH_MESSAGE);
        }
        if (PerceivedText.hasControlCharacters(trimmed)) {
            throw new InvalidValueException(
                    FIELD, "channel_name_control_characters", "Channel name must not contain control characters.");
        }
        if (PerceivedText.count(trimmed) > MAX_LENGTH) {
            throw new InvalidValueException(FIELD, "channel_name_length", LENGTH_MESSAGE);
        }
        value = trimmed;
    }

    public static ChannelName of(String raw) {
        return new ChannelName(raw);
    }
}
