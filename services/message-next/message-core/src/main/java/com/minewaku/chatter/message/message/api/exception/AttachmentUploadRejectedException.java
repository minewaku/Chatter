package com.minewaku.chatter.message.message.api.exception;

import java.util.Locale;

/** An upload request, an upload completion or the use of an upload in a message was refused. Never echoes input. */
public class AttachmentUploadRejectedException extends RuntimeException {

    public enum Reason {
        /** More files than one message can hold. */
        TOO_MANY_FILES,
        /** The file is larger than allowed. */
        FILE_TOO_LARGE,
        /** The stored file is empty. */
        EMPTY_FILE,
        /** The file was declared as an image but its bytes are not one we can read. */
        UNREADABLE_IMAGE,
        /** No upload of this user has this id (never issued, already deleted, or refused). */
        UPLOAD_NOT_FOUND,
        /** The upload ticket expired; request a new one. */
        UPLOAD_EXPIRED,
        /** The ticket is valid but the file has not arrived at the storage yet. */
        UPLOAD_INCOMPLETE,
        /**
         * At least one attachment named in a message cannot be used: not completed, expired, owned by someone else,
         * asked for another channel, or already sent with another message. Nothing was claimed.
         */
        ATTACHMENT_NOT_USABLE
    }

    private final Reason reason;

    public AttachmentUploadRejectedException(Reason reason) {
        super("attachment upload rejected: " + reason.name().toLowerCase(Locale.ROOT));
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
