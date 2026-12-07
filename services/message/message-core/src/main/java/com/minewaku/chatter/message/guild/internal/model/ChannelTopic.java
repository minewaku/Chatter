package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.text.PerceivedText;

/** A channel topic: at most 1024 user-perceived characters after trimming, may be empty, no control characters. */
public record ChannelTopic(String value) {

    public static final String FIELD = "topic";
    public static final int MAX_LENGTH = 1024;
    private static final String LENGTH_MESSAGE = "Channel topic must be at most 1024 characters.";

    public ChannelTopic {
        if (value == null) {
            value = "";
        }
        if (value.length() > PerceivedText.rawLimit(MAX_LENGTH)) {
            throw new InvalidValueException(FIELD, "channel_topic_length", LENGTH_MESSAGE);
        }
        String trimmed = value.strip();
        if (PerceivedText.hasControlCharacters(trimmed)) {
            throw new InvalidValueException(
                    FIELD, "channel_topic_control_characters", "Channel topic must not contain control characters.");
        }
        if (PerceivedText.count(trimmed) > MAX_LENGTH) {
            throw new InvalidValueException(FIELD, "channel_topic_length", LENGTH_MESSAGE);
        }
        value = trimmed;
    }

    public static ChannelTopic of(String raw) {
        return new ChannelTopic(raw);
    }
}
