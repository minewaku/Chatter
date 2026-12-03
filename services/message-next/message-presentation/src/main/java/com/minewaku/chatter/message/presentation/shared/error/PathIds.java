package com.minewaku.chatter.message.presentation.shared.error;

/** Reads ids from paths and bodies. Ids travel as strings because they do not fit in a JavaScript number. */
public final class PathIds {

    private PathIds() {}

    /** A positive whole number, or {@link InvalidIdentifierException} naming {@code field}. */
    public static long positive(String text, String field) {
        try {
            long value = Long.parseLong(text);
            if (value > 0) {
                return value;
            }
        } catch (NumberFormatException e) {
            // reported below
        }
        throw new InvalidIdentifierException(field);
    }

    /** Like {@link #positive(String, String)}, null for null. */
    public static Long positiveOrNull(String text, String field) {
        return text == null ? null : positive(text, field);
    }
}
