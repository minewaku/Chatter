package com.minewaku.chatter.message.shared.text;

import java.text.BreakIterator;
import java.util.Locale;

/** The text rules shared by every name and description: control characters, and counting what a person sees. */
public final class PerceivedText {

    /** Raw input longer than this many UTF-16 units is refused before any counting, to bound the work. */
    public static final int MAX_RAW_UNITS = 1024;

    private PerceivedText() {}

    /** The raw length past which input for a field of {@code maxLength} perceived characters is refused unread. */
    public static int rawLimit(int maxLength) {
        return Math.max(MAX_RAW_UNITS, 4 * maxLength);
    }

    /**
     * Control characters, line and paragraph separators, and invisible format characters (zero-width space,
     * direction overrides, byte-order mark). The joiners and the tag characters that emoji sequences are built from
     * are allowed.
     */
    public static boolean hasControlCharacters(String text) {
        return text.codePoints().anyMatch(PerceivedText::isControl);
    }

    public static boolean isControl(int codePoint) {
        if (Character.isISOControl(codePoint)) {
            return true;
        }
        return switch (Character.getType(codePoint)) {
            case Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> true;
            case Character.FORMAT -> !isEmojiGlue(codePoint);
            default -> false;
        };
    }

    private static boolean isEmojiGlue(int codePoint) {
        return codePoint == 0x200C // zero width non-joiner (needed by some scripts)
                || codePoint == 0x200D // zero width joiner
                || (codePoint >= 0xE0020 && codePoint <= 0xE007F); // tag characters in flag sequences
    }

    /** Extended grapheme clusters, so a family emoji or an accented letter counts as one. */
    public static int count(String text) {
        BreakIterator iterator = BreakIterator.getCharacterInstance(Locale.ROOT);
        iterator.setText(text);
        int count = 0;
        iterator.first();
        while (iterator.next() != BreakIterator.DONE) {
            count++;
        }
        return count;
    }
}
