package com.minewaku.chatter.message.presentation.shared.error;

import org.springframework.http.HttpStatus;

/**
 * Stable machine-readable error codes, with the names, statuses and messages profile and identity-access use, plus the
 * ones attachments and guilds need. Each message is fixed and never contains submitted values.
 */
public enum ErrorCode {
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "The request contains invalid values."),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "The request could not be read."),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Authentication is required."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Access is denied."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "The resource was not found."),
    UPLOAD_INCOMPLETE(HttpStatus.CONFLICT, "The file has not been fully uploaded yet."),
    UPLOAD_EXPIRED(HttpStatus.GONE, "The upload ticket has expired."),
    ATTACHMENT_REJECTED(HttpStatus.UNPROCESSABLE_ENTITY, "The attachment was rejected."),
    ATTACHMENT_NOT_USABLE(HttpStatus.CONFLICT, "An attachment cannot be sent with this message."),
    IMAGE_REJECTED(HttpStatus.UNPROCESSABLE_ENTITY, "The image was rejected."),
    INVITE_UNUSABLE(HttpStatus.GONE, "The invite has expired or has been used up."),
    OWNER_CANNOT_LEAVE(HttpStatus.CONFLICT, "The owner must transfer ownership or delete the guild."),
    OWNER_PROTECTED(HttpStatus.CONFLICT, "The owner cannot be kicked or banned."),
    NOT_A_MEMBER(HttpStatus.UNPROCESSABLE_ENTITY, "The user is not a member of the guild."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "The method is not allowed for this resource."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "The content type is not supported."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred."),
    SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "The service is temporarily unavailable.");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus status() {
        return status;
    }

    public String message() {
        return message;
    }

    /** The lowercase wire identifier, for example {@code validation_failed}. */
    public String code() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
