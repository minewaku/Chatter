package com.minewaku.chatter.message.message.internal.model;

import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.text.PerceivedText;
import java.util.Objects;

/**
 * A file that was sent with a message. Where it is stored is derived from the channel and {@code id}, so nothing about
 * the location is kept here. {@code width} and {@code height} are both null for anything that is not an image or a
 * video. Which types and sizes are accepted is a policy of the upload, not of this record.
 */
public record Attachment(
        AttachmentId id, String fileName, String contentType, long size, Integer width, Integer height) {

    public static final int MAX_FILE_NAME_LENGTH = 255;
    public static final int MAX_CONTENT_TYPE_LENGTH = 127;

    public Attachment {
        Objects.requireNonNull(id, "attachment id must not be null");
        if (fileName == null || fileName.isBlank() || fileName.length() > MAX_FILE_NAME_LENGTH) {
            throw new InvalidValueException("fileName", "file_name_length", "File name must be 1 to 255 characters.");
        }
        if (PerceivedText.hasControlCharacters(fileName)
                || fileName.indexOf('/') >= 0
                || fileName.indexOf('\\') >= 0) {
            throw new InvalidValueException(
                    "fileName", "file_name_characters", "File name must not contain control characters or slashes.");
        }
        if (contentType == null
                || contentType.length() > MAX_CONTENT_TYPE_LENGTH
                || contentType.indexOf('/') <= 0
                || contentType.endsWith("/")) {
            throw new InvalidValueException(
                    "contentType", "content_type_invalid", "Content type must look like type/subtype.");
        }
        if (size <= 0) {
            throw new InvalidValueException("size", "size_invalid", "File size must be positive.");
        }
        if ((width == null) != (height == null) || (width != null && (width <= 0 || height <= 0))) {
            throw new InvalidValueException(
                    "dimensions", "dimensions_invalid", "Width and height go together and must be positive.");
        }
    }
}
