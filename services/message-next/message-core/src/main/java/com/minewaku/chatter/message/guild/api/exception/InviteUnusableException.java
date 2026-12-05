package com.minewaku.chatter.message.guild.api.exception;

import java.util.Locale;

/** The invite exists but cannot let anyone in any more. */
public class InviteUnusableException extends RuntimeException {

    public enum Reason {
        EXPIRED,
        USED_UP
    }

    private final Reason reason;

    public InviteUnusableException(Reason reason) {
        super("invite unusable: " + reason.name().toLowerCase(Locale.ROOT));
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
