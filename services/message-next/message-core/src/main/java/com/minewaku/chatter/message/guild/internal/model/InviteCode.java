package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import java.util.Locale;

/**
 * The code people share to join a guild: 8 characters from an alphabet without the look-alikes (no 0, O, 1, I, L).
 * Typed codes are accepted in any case and with surrounding spaces; the stored form is upper case.
 */
public record InviteCode(String value) {

    public static final String FIELD = "code";
    public static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    public static final int LENGTH = 8;

    public InviteCode {
        if (value == null) {
            throw invalid();
        }
        String normalized = value.strip().toUpperCase(Locale.ROOT);
        if (normalized.length() != LENGTH || !normalized.chars().allMatch(c -> ALPHABET.indexOf(c) >= 0)) {
            throw invalid();
        }
        value = normalized;
    }

    public static InviteCode of(String raw) {
        return new InviteCode(raw);
    }

    private static InvalidValueException invalid() {
        return new InvalidValueException(FIELD, "invite_code_invalid", "Invite code must be 8 letters or digits.");
    }
}
