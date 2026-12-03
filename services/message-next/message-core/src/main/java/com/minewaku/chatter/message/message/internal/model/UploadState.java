package com.minewaku.chatter.message.message.internal.model;

/**
 * Where one ledger row is in its life. A file that a message references has no row once its upload ticket is closed.
 */
public enum UploadState {
    /** A ticket was issued; the file may or may not have arrived. */
    PENDING,
    /** The file arrived and was checked; it waits to be sent with a message. */
    UPLOADED,
    /** A send took it for a message that may or may not have been written yet. */
    CLAIMED,
    /** The message holding it is being deleted. */
    RELEASING,
    /** The file was refused and only waits to be deleted. */
    DISCARDED
}
