package com.minewaku.chatter.message.presentation.shared.error;

import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.exception.GuildIconRejectedException;
import com.minewaku.chatter.message.guild.api.exception.InviteNotFoundException;
import com.minewaku.chatter.message.guild.api.exception.InviteUnusableException;
import com.minewaku.chatter.message.guild.api.exception.NotAMemberException;
import com.minewaku.chatter.message.guild.api.exception.OwnerCannotLeaveException;
import com.minewaku.chatter.message.guild.api.exception.OwnerProtectedException;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageNotFoundException;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.exception.StorageUnavailableException;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Maps every failure to the single {@link ApiError} body. Messages are fixed per {@link ErrorCode} or state the rule
 * broken; submitted values are never echoed. Only the code, the exception class and a correlation id are logged.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiError> unauthenticated() {
        return body(ErrorCode.UNAUTHENTICATED);
    }

    @ExceptionHandler(InvalidIdentifierException.class)
    ResponseEntity<ApiError> invalidIdentifier(InvalidIdentifierException exception) {
        return fieldError(exception.field(), "The id must be a positive whole number.");
    }

    /** The message states the rule and the real limits and never the submitted value. */
    @ExceptionHandler(InvalidValueException.class)
    ResponseEntity<ApiError> invalidValue(InvalidValueException exception) {
        return fieldError(exception.field(), exception.getMessage());
    }

    /**
     * A refused upload, completion or use of an attachment. An unknown, expired or unfinished upload has its own status
     * so a client knows whether to retry, wait or start over; a file the rules reject is a 422 naming the rule.
     */
    @ExceptionHandler(AttachmentUploadRejectedException.class)
    ResponseEntity<ApiError> attachmentRejected(AttachmentUploadRejectedException exception) {
        return switch (exception.reason()) {
            case UPLOAD_NOT_FOUND -> body(ErrorCode.NOT_FOUND);
            case UPLOAD_EXPIRED -> body(ErrorCode.UPLOAD_EXPIRED);
            case UPLOAD_INCOMPLETE -> body(ErrorCode.UPLOAD_INCOMPLETE);
            case ATTACHMENT_NOT_USABLE -> body(ErrorCode.ATTACHMENT_NOT_USABLE);
            case TOO_MANY_FILES, FILE_TOO_LARGE, EMPTY_FILE, UNREADABLE_IMAGE -> ResponseEntity.status(
                            ErrorCode.ATTACHMENT_REJECTED.status())
                    .body(ApiError.of(
                            ErrorCode.ATTACHMENT_REJECTED,
                            List.of(new ApiError.FieldError("attachment", ruleMessage(exception.reason())))));
        };
    }

    private static String ruleMessage(AttachmentUploadRejectedException.Reason reason) {
        return switch (reason) {
            case TOO_MANY_FILES -> "A message holds at most 10 attachments.";
            case FILE_TOO_LARGE -> "The file is larger than allowed.";
            case EMPTY_FILE -> "The file is empty.";
            case UNREADABLE_IMAGE -> "The file could not be read as the image it was declared to be.";
            default -> "The attachment was rejected.";
        };
    }

    @ExceptionHandler({MessageAccessDeniedException.class, GuildAccessDeniedException.class})
    ResponseEntity<ApiError> accessDenied() {
        return body(ErrorCode.FORBIDDEN);
    }

    /** Like attachments: unknown, expired and unfinished uploads have their own status, a refused file is a 422. */
    @ExceptionHandler(GuildIconRejectedException.class)
    ResponseEntity<ApiError> iconRejected(GuildIconRejectedException exception) {
        return switch (exception.reason()) {
            case UPLOAD_NOT_FOUND -> body(ErrorCode.NOT_FOUND);
            case UPLOAD_EXPIRED -> body(ErrorCode.UPLOAD_EXPIRED);
            case UPLOAD_INCOMPLETE -> body(ErrorCode.UPLOAD_INCOMPLETE);
            case FORMAT_NOT_ALLOWED, FILE_TOO_LARGE, DIMENSIONS_NOT_ALLOWED, UNREADABLE_IMAGE -> ResponseEntity.status(
                            ErrorCode.IMAGE_REJECTED.status())
                    .body(ApiError.of(
                            ErrorCode.IMAGE_REJECTED,
                            List.of(new ApiError.FieldError("icon", iconMessage(exception.reason())))));
        };
    }

    private static String iconMessage(GuildIconRejectedException.Reason reason) {
        return switch (reason) {
            case FORMAT_NOT_ALLOWED -> "The icon must be a JPEG, PNG or WebP image.";
            case FILE_TOO_LARGE -> "The icon is larger than allowed.";
            case DIMENSIONS_NOT_ALLOWED -> "The icon is wider or taller than allowed.";
            case UNREADABLE_IMAGE -> "The file could not be read as an image.";
            default -> "The icon was rejected.";
        };
    }

    @ExceptionHandler(InviteNotFoundException.class)
    ResponseEntity<ApiError> inviteNotFound() {
        return body(ErrorCode.NOT_FOUND);
    }

    @ExceptionHandler(InviteUnusableException.class)
    ResponseEntity<ApiError> inviteUnusable() {
        return body(ErrorCode.INVITE_UNUSABLE);
    }

    @ExceptionHandler(OwnerCannotLeaveException.class)
    ResponseEntity<ApiError> ownerCannotLeave() {
        return body(ErrorCode.OWNER_CANNOT_LEAVE);
    }

    @ExceptionHandler(OwnerProtectedException.class)
    ResponseEntity<ApiError> ownerProtected() {
        return body(ErrorCode.OWNER_PROTECTED);
    }

    @ExceptionHandler(NotAMemberException.class)
    ResponseEntity<ApiError> notAMember() {
        return body(ErrorCode.NOT_A_MEMBER);
    }

    @ExceptionHandler(MessageNotFoundException.class)
    ResponseEntity<ApiError> messageNotFound() {
        return body(ErrorCode.NOT_FOUND);
    }

    @ExceptionHandler(StorageUnavailableException.class)
    ResponseEntity<ApiError> storageUnavailable() {
        return body(ErrorCode.SERVICE_UNAVAILABLE);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ApiError> constraintViolation(ConstraintViolationException exception) {
        List<ApiError.FieldError> errors = exception.getConstraintViolations().stream()
                .map(violation -> new ApiError.FieldError(violation.getPropertyPath().toString(), violation.getMessage()))
                .toList();
        return ResponseEntity.status(ErrorCode.VALIDATION_FAILED.status())
                .body(ApiError.of(ErrorCode.VALIDATION_FAILED, errors));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception exception) throws Exception {
        if (exception instanceof AccessDeniedException) {
            throw exception; // authorization failures belong to the security chain
        }
        String correlationId = UUID.randomUUID().toString();
        log.error(
                "code={} exception={} correlationId={}",
                ErrorCode.INTERNAL_ERROR.code(),
                exception.getClass().getName(),
                correlationId,
                exception);
        return body(ErrorCode.INTERNAL_ERROR);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ApiError.FieldError> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiError.FieldError(error.getField(), error.getDefaultMessage()))
                .toList();
        return ResponseEntity.status(ErrorCode.VALIDATION_FAILED.status())
                .body(ApiError.of(ErrorCode.VALIDATION_FAILED, errors));
    }

    /**
     * Framework exceptions (unreadable body, wrong media type or method, unknown path, missing parameter) are
     * rewritten into the standard shape; the framework's own message is dropped.
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        ErrorCode code = codeFor(statusCode);
        return ResponseEntity.status(code.status()).headers(headers).body(ApiError.of(code));
    }

    private static ErrorCode codeFor(HttpStatusCode status) {
        return switch (status.value()) {
            case 404 -> ErrorCode.NOT_FOUND;
            case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
            case 415 -> ErrorCode.UNSUPPORTED_MEDIA_TYPE;
            case 500 -> ErrorCode.INTERNAL_ERROR;
            default -> ErrorCode.MALFORMED_REQUEST;
        };
    }

    private static ResponseEntity<ApiError> fieldError(String field, String message) {
        return ResponseEntity.status(ErrorCode.VALIDATION_FAILED.status())
                .body(ApiError.of(ErrorCode.VALIDATION_FAILED, List.of(new ApiError.FieldError(field, message))));
    }

    private static ResponseEntity<ApiError> body(ErrorCode code) {
        return ResponseEntity.status(code.status()).body(ApiError.of(code));
    }
}
