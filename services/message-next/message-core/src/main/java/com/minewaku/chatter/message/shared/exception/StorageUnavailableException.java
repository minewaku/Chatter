package com.minewaku.chatter.message.shared.exception;

/** The file storage could not be reached or answered with an error. Raised by the storage adapter; safe to retry. */
public class StorageUnavailableException extends RuntimeException {

    public StorageUnavailableException(String message) {
        super(message);
    }

    public StorageUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
