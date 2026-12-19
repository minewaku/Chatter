package com.minewaku.chatter.message.message.internal.model;

import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.text.PerceivedText;

/**
 * One Unicode emoji used as a reaction: a single grapheme cluster that starts with an emoji code point and is made only
 * of emoji and emoji component code points, with at least one that shows it as an emoji (emoji presentation, a skin
 * tone, the emoji variation selector, a keycap or a pictograph). So {@code "👍"}, {@code "👍🏽"}, {@code "👨‍👩‍👧"}, {@code "🇻🇳"} and {@code "1️⃣"} pass, while
 * {@code "a"}, {@code "1"}, {@code "👍👍"} and {@code "👍 "} do not.
 *
 * <p>A lone emoji that is drawn as text by default, such as {@code "❤"}, is stored with the emoji variation selector
 * ({@code "❤️"}), so a keyboard and a picker that differ only in that selector react with the same emoji.
 */
public record Emoji(String value) {

    public static final String FIELD = "emoji";

    /** Longer than any emoji sequence Unicode defines; bounds the work before the value is read. */
    static final int MAX_UTF16_UNITS = 64;

    private static final int VARIATION_SELECTOR_EMOJI = 0xFE0F;
    private static final int ZERO_WIDTH_JOINER = 0x200D;
    private static final int COMBINING_KEYCAP = 0x20E3;

    public Emoji {
        if (value == null || value.isEmpty() || value.length() > MAX_UTF16_UNITS) {
            throw invalid();
        }
        if (PerceivedText.count(value) != 1) {
            throw invalid();
        }
        if (!Character.isEmoji(value.codePointAt(0)) || !value.codePoints().allMatch(Emoji::isEmojiPart)) {
            throw invalid();
        }
        if (value.codePoints().noneMatch(Emoji::showsAsEmoji)) {
            throw invalid();
        }
        if (value.codePointCount(0, value.length()) == 1 && !Character.isEmojiPresentation(value.codePointAt(0))) {
            value = value + Character.toString(VARIATION_SELECTOR_EMOJI);
        }
    }

    public static Emoji of(String raw) {
        return new Emoji(raw);
    }

    private static boolean isEmojiPart(int codePoint) {
        return Character.isEmoji(codePoint)
                || Character.isEmojiComponent(codePoint)
                || codePoint == ZERO_WIDTH_JOINER
                || codePoint == VARIATION_SELECTOR_EMOJI;
    }

    private static boolean showsAsEmoji(int codePoint) {
        return Character.isEmojiPresentation(codePoint)
                || Character.isEmojiModifier(codePoint)
                || Character.isExtendedPictographic(codePoint)
                || codePoint == VARIATION_SELECTOR_EMOJI
                || codePoint == COMBINING_KEYCAP;
    }

    private static InvalidValueException invalid() {
        return new InvalidValueException(FIELD, "emoji_invalid", "Reaction must be a single emoji.");
    }
}
