package com.minewaku.chatter.message.message.internal.application.command;

import java.util.Objects;

/** What the bytes of a stored file really are: read from the file itself, never from what a client claimed. */
public record SniffedImage(String format, String contentType, int width, int height) {

    public SniffedImage {
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(contentType, "contentType");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("dimensions must be positive");
        }
    }
}
