package com.minewaku.chatter.message.guild.api.exception;

import java.util.Locale;

/** A guild icon upload, or its commit, was refused. */
public class GuildIconRejectedException extends RuntimeException {

    public enum Reason {
        /** No such ticket for this guild. */
        UPLOAD_NOT_FOUND,
        /** The ticket expired before the commit. */
        UPLOAD_EXPIRED,
        /** The file has not arrived yet. */
        UPLOAD_INCOMPLETE,
        /** Not a JPEG, PNG or WebP image. */
        FORMAT_NOT_ALLOWED,
        FILE_TOO_LARGE,
        /** Wider or taller than allowed. */
        DIMENSIONS_NOT_ALLOWED,
        /** The file is not an image the service can read. */
        UNREADABLE_IMAGE
    }

    private final Reason reason;

    public GuildIconRejectedException(Reason reason) {
        super("guild icon rejected: " + reason.name().toLowerCase(Locale.ROOT));
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
