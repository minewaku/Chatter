package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.text.PerceivedText;

/** A guild description: at most 1000 user-perceived characters after trimming, may be empty, no control characters. */
public record GuildDescription(String value) {

    public static final String FIELD = "description";
    public static final int MAX_LENGTH = 1000;
    private static final String LENGTH_MESSAGE = "Guild description must be at most 1000 characters.";

    public GuildDescription {
        if (value == null) {
            value = "";
        }
        if (value.length() > PerceivedText.rawLimit(MAX_LENGTH)) {
            throw new InvalidValueException(FIELD, "guild_description_length", LENGTH_MESSAGE);
        }
        String trimmed = value.strip();
        if (PerceivedText.hasControlCharacters(trimmed)) {
            throw new InvalidValueException(
                    FIELD, "guild_description_control_characters",
                    "Guild description must not contain control characters.");
        }
        if (PerceivedText.count(trimmed) > MAX_LENGTH) {
            throw new InvalidValueException(FIELD, "guild_description_length", LENGTH_MESSAGE);
        }
        value = trimmed;
    }

    public static GuildDescription of(String raw) {
        return new GuildDescription(raw);
    }
}
