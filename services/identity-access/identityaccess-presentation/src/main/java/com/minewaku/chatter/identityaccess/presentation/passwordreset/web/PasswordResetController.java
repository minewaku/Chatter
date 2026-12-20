package com.minewaku.chatter.identityaccess.presentation.passwordreset.web;

import com.minewaku.chatter.identityaccess.presentation.passwordreset.dto.RequestPasswordResetRequest;
import com.minewaku.chatter.identityaccess.presentation.passwordreset.dto.ResetPasswordRequest;
import com.minewaku.chatter.identityaccess.presentation.shared.error.ApiErrors;
import com.minewaku.chatter.identityaccess.presentation.shared.error.ErrorCode;
import com.minewaku.chatter.identityaccess.presentation.shared.openapi.DocumentedErrors;
import com.minewaku.chatter.identityaccess.user.api.command.RequestPasswordResetUseCase;
import com.minewaku.chatter.identityaccess.user.api.command.ResetPasswordUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public password reset: ask for a link, then set a new password with the mailed token. The token travels in a body and
 * only a POST uses it, so a mail scanner that opens the link changes nothing.
 */
@Tag(name = "Password reset", description = "Set a new password with a token mailed to the account's address.")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth/password-reset")
public class PasswordResetController {

    private final RequestPasswordResetUseCase requestReset;
    private final ResetPasswordUseCase resetPassword;

    @Operation(
            summary = "Request a password reset email (accepted for any well-formed address unless it is asked for too"
                    + " often)")
    @ApiResponse(
            responseCode = "202",
            description = "Accepted, whether or not the address has an account and whether or not the mail could be sent")
    @DocumentedErrors({
        ErrorCode.VALIDATION_FAILED,
        ErrorCode.MALFORMED_REQUEST,
        ErrorCode.TOO_MANY_ATTEMPTS,
        ErrorCode.UNSUPPORTED_MEDIA_TYPE,
        ErrorCode.SERVICE_UNAVAILABLE
    })
    @PostMapping("/request")
    public ResponseEntity<Void> request(@Valid @RequestBody RequestPasswordResetRequest request) {
        requestReset.handle(new RequestPasswordResetUseCase.Command(request.email()));
        return ResponseEntity.accepted().build();
    }

    @Operation(summary = "Set a new password with the mailed token and end all of the account's sessions")
    @ApiResponse(responseCode = "204", description = "Password changed; sign in with the new one")
    @DocumentedErrors({
        ErrorCode.VALIDATION_FAILED,
        ErrorCode.MALFORMED_REQUEST,
        ErrorCode.INVALID_OR_EXPIRED_TOKEN,
        ErrorCode.UNSUPPORTED_MEDIA_TYPE,
        ErrorCode.SERVICE_UNAVAILABLE
    })
    @PostMapping("/confirm")
    public ResponseEntity<?> confirm(@Valid @RequestBody ResetPasswordRequest request) {
        ResetPasswordUseCase.Result result =
                resetPassword.handle(new ResetPasswordUseCase.Command(request.token(), request.newPassword()));
        return result.reset()
                ? ResponseEntity.noContent().build()
                : ApiErrors.response(ErrorCode.INVALID_OR_EXPIRED_TOKEN);
    }
}
