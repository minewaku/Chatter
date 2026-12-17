package com.minewaku.chatter.message.message.internal.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class EmojiTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "👍", // emoji presentation
        "👍🏽", // with a skin tone
        "👨‍👩‍👧", // joined family
        "🏳️‍🌈", // joined with a variation selector
        "🇻🇳", // flag, two regional indicators
        "🏴󠁧󠁢󠁳󠁣󠁴󠁿", // subdivision flag, tag characters
        "1️⃣", // keycap
        "❤️", // text default made emoji by its selector
        "🫠" // recent emoji
    })
    void acceptsOneEmoji(String raw) {
        assertThat(Emoji.of(raw).value()).isEqualTo(raw);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "a", "1", "#", "👍👍", "👍 ", " 👍", "ab", "\u200D", "\uFE0F", "\u20E3", "\uFE0F👍", "👍\u0000"})
    void refusesAnythingElse(String raw) {
        assertThatThrownBy(() -> Emoji.of(raw))
                .isInstanceOfSatisfying(InvalidValueException.class, e -> {
                    assertThat(e.field()).isEqualTo("emoji");
                    assertThat(e.rule()).isEqualTo("emoji_invalid");
                });
    }

    @Test
    void refusesNull() {
        assertThatThrownBy(() -> Emoji.of(null)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void refusesOverlongInputUnread() {
        assertThatThrownBy(() -> Emoji.of("👍".repeat(Emoji.MAX_UTF16_UNITS)))
                .isInstanceOf(InvalidValueException.class);
    }

    @Test
    void addsTheEmojiSelectorToALoneTextDefaultEmoji() {
        assertThat(Emoji.of("❤").value()).isEqualTo("❤️");
        assertThat(Emoji.of("❤")).isEqualTo(Emoji.of("❤️"));
        assertThat(Emoji.of("☺").value()).isEqualTo("☺\uFE0F");
    }
}
