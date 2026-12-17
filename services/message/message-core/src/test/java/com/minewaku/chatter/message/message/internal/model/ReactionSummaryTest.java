package com.minewaku.chatter.message.message.internal.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ReactionSummaryTest {

    @Test
    void holdsAPositiveCount() {
        ReactionSummary summary = new ReactionSummary(Emoji.of("👍"), 3, true);
        assertThat(summary.count()).isEqualTo(3);
        assertThat(summary.me()).isTrue();
    }

    @Test
    void refusesAnEmptyCount() {
        assertThatThrownBy(() -> new ReactionSummary(Emoji.of("👍"), 0, false))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
