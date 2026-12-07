package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException.Reason;
import com.minewaku.chatter.message.message.internal.model.Attachment;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The limits of an attachment upload and the lifetimes of its ledger rows.
 *
 * @param maxBytes the largest file accepted
 * @param ticketLifetime how long an upload ticket works
 * @param uploadedLifetime how long a completed upload waits to be sent with a message
 * @param grace how long past an expiry a file is still left alone (a slow upload may still be arriving), and how long
 *     a claimed or releasing row waits before the sweeper checks it against its message. Must be far longer than the
 *     slowest send request.
 * @param inspectBytes how many first bytes of a stored file are read to tell what it is
 */
public record AttachmentPolicy(
        long maxBytes, Duration ticketLifetime, Duration uploadedLifetime, Duration grace, int inspectBytes) {

    private static final Set<String> SNIFFABLE_IMAGE_TYPES =
            Set.of("image/png", "image/jpeg", "image/webp", "image/gif");

    /** What the client declared when asking for a ticket; nothing here is known to be true yet. */
    public Optional<Reason> checkRequest(Attachment declared) {
        return declared.size() > maxBytes ? Optional.of(Reason.FILE_TOO_LARGE) : Optional.empty();
    }

    /** What the stored file really is, by its length. */
    public Optional<Reason> checkStoredSize(long size) {
        if (size <= 0) {
            return Optional.of(Reason.EMPTY_FILE);
        }
        return size > maxBytes ? Optional.of(Reason.FILE_TOO_LARGE) : Optional.empty();
    }

    /** True for the image types whose bytes this service reads; a file declared as one of them must really be one. */
    public static boolean isSniffableImage(String contentType) {
        return contentType != null && SNIFFABLE_IMAGE_TYPES.contains(contentType.strip().toLowerCase(Locale.ROOT));
    }
}
