package com.minewaku.chatter.message.shared.model;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** The identity of one uploaded image, such as a guild icon. Ids come from a time-ordered generator (UUIDv7). */
public record ImageId(UUID value) {

    private static final int UUID_TEXT_LENGTH = 36;

    public ImageId {
        Objects.requireNonNull(value, "image id must not be null");
    }

    /** For text that did not come from a client: anything but a UUID is a bug, so it is rejected. */
    public static ImageId of(String text) {
        return tryParse(text).orElseThrow(() -> new IllegalArgumentException("image id must be a UUID"));
    }

    /** For text that came from a client: anything but the text form of a UUID is an ordinary "no", not an error. */
    public static Optional<ImageId> tryParse(String text) {
        if (text == null || text.length() != UUID_TEXT_LENGTH) {
            return Optional.empty();
        }
        try {
            return Optional.of(new ImageId(UUID.fromString(text)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
