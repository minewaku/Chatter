package com.minewaku.chatter.message.message.internal.model;

import java.util.Objects;

/**
 * How one emoji stands on one message, as one viewer sees it: how many users reacted with it and whether the viewer
 * is one of them.
 */
public record ReactionSummary(Emoji emoji, int count, boolean me) {

    /** Different emoji one message may carry; one more is refused, more users on an existing one are not. */
    public static final int MAX_EMOJI_PER_MESSAGE = 20;

    public ReactionSummary {
        Objects.requireNonNull(emoji, "emoji must not be null");
        if (count <= 0) {
            throw new IllegalArgumentException("reaction count must be positive");
        }
    }
}
