package com.minewaku.chatter.message.message.api.exception;

import java.util.Locale;

/** The caller may not do this in the channel or to this message. */
public class MessageAccessDeniedException extends RuntimeException {

    public enum Reason {
        /** The caller is not a member of the guild the channel belongs to, or the channel does not exist. */
        NOT_A_MEMBER,
        /** Only the author (or, to delete, the guild's owner) may do this to the message. */
        NOT_THE_AUTHOR,
        /** Only the guild's owner may do this to another member's reaction. */
        NOT_THE_OWNER
    }

    private final Reason reason;

    public MessageAccessDeniedException(Reason reason) {
        super("message access denied: " + reason.name().toLowerCase(Locale.ROOT));
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
