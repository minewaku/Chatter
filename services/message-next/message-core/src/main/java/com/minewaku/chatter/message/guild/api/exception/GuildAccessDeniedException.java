package com.minewaku.chatter.message.guild.api.exception;

import java.util.Locale;

/** The caller may not do this in the guild. A guild or channel that does not exist gives the same answer. */
public class GuildAccessDeniedException extends RuntimeException {

    public enum Reason {
        /** The caller is not a member of the guild, or the guild or channel does not exist. */
        NOT_A_MEMBER,
        /** Only the owner may do this. */
        NOT_THE_OWNER,
        /** The user is banned from the guild. */
        BANNED
    }

    private final Reason reason;

    public GuildAccessDeniedException(Reason reason) {
        super("guild access denied: " + reason.name().toLowerCase(Locale.ROOT));
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
