package com.minewaku.chatter.message.message.api.exception;

/** The file storage could not be reached or answered with an error. Raised by the storage adapter; safe to retry. */
public class AttachmentStorageUnavailableException extends RuntimeException {

    public AttachmentStorageUnavailableException(String message) {
        super(message);
    }

    public AttachmentStorageUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
