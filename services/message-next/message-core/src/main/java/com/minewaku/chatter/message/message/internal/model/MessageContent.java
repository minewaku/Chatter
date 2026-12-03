package com.minewaku.chatter.message.message.internal.model;

import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.text.PerceivedText;

/**
 * The text of a message: at most 4000 user-perceived characters after trimming, may be empty (a message with
 * attachments needs no text), no control characters except line breaks and tabs.
 */
public record MessageContent(String value) {

    public static final String FIELD = "content";
    public static final int MAX_LENGTH = 4000;
    private static final String LENGTH_MESSAGE = "Message must be at most 4000 characters.";

    public MessageContent {
        if (value == null) {
            value = "";
        }
        if (value.length() > PerceivedText.rawLimit(MAX_LENGTH)) {
            throw new InvalidValueException(FIELD, "message_length", LENGTH_MESSAGE);
        }
        String trimmed = value.strip();
        if (trimmed.codePoints().anyMatch(MessageContent::isForbidden)) {
            throw new InvalidValueException(
                    FIELD, "message_control_characters", "Message must not contain control characters.");
        }
        if (PerceivedText.count(trimmed) > MAX_LENGTH) {
            throw new InvalidValueException(FIELD, "message_length", LENGTH_MESSAGE);
        }
        value = trimmed;
    }

    public static MessageContent of(String raw) {
        return new MessageContent(raw);
    }

    public boolean isEmpty() {
        return value.isEmpty();
    }

    private static boolean isForbidden(int codePoint) {
        if (codePoint == '\n' || codePoint == '\r' || codePoint == '\t') {
            return false;
        }
        return PerceivedText.isControl(codePoint);
    }
}
