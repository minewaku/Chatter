package com.minewaku.chatter.message.message.internal.model;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** The identity of one uploaded attachment. Ids come from a time-ordered generator (UUIDv7). */
public record AttachmentId(UUID value) {

    private static final int UUID_TEXT_LENGTH = 36;

    public AttachmentId {
        Objects.requireNonNull(value, "attachment id must not be null");
    }

    /** For text that did not come from a client: anything but a UUID is a bug, so it is rejected. */
    public static AttachmentId of(String text) {
        return tryParse(text).orElseThrow(() -> new IllegalArgumentException("attachment id must be a UUID"));
    }

    /** For text that came from a client: anything but the text form of a UUID is an ordinary "no", not an error. */
    public static Optional<AttachmentId> tryParse(String text) {
        if (text == null || text.length() != UUID_TEXT_LENGTH) {
            return Optional.empty();
        }
        try {
            return Optional.of(new AttachmentId(UUID.fromString(text)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
