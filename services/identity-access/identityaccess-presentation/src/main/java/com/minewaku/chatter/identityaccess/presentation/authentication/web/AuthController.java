package com.minewaku.chatter.identityaccess.presentation.authentication.web;

import com.minewaku.chatter.identityaccess.authentication.api.command.AuthenticateUseCase;
import com.minewaku.chatter.identityaccess.presentation.authentication.dto.AccessTokenResponse;
import com.minewaku.chatter.identityaccess.presentation.authentication.dto.AuthenticateRequest;
import com.minewaku.chatter.identityaccess.presentation.authentication.dto.RegisterRequest;
import com.minewaku.chatter.identityaccess.presentation.authentication.dto.RegisterResponse;
import com.minewaku.chatter.identityaccess.presentation.authentication.support.DeviceLabelResolver;
import com.minewaku.chatter.identityaccess.presentation.authentication.support.RefreshCookies;
import com.minewaku.chatter.identityaccess.presentation.shared.error.ApiErrors;
import com.minewaku.chatter.identityaccess.presentation.shared.error.ErrorCode;
import com.minewaku.chatter.identityaccess.presentation.shared.openapi.DocumentedErrors;
import com.minewaku.chatter.identityaccess.user.api.command.RegisterUserUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public account entry points: registration and sign-in. */
@Tag(name = "Authentication", description = "Registration and sign-in. No credential required.")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final RegisterUserUseCase register;
    private final AuthenticateUseCase authenticate;
    private final DeviceLabelResolver deviceLabels;
    private final RefreshCookies refreshCookies;

    @Operation(summary = "Register a new account")
    @ApiResponse(
            responseCode = "201",
            description = "Account created; a verification email is requested (`verificationMailSent` is false when it"
                    + " could not be sent right now)",
            content = @Content(schema = @Schema(implementation = RegisterResponse.class)))
    @DocumentedErrors({
        ErrorCode.VALIDATION_FAILED,
        ErrorCode.MALFORMED_REQUEST,
        ErrorCode.ACCOUNT_ALREADY_EXISTS,
        ErrorCode.VERIFICATION_PENDING,
        ErrorCode.UNSUPPORTED_MEDIA_TYPE
    })
    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {
        RegisterUserUseCase.Result result = register.handle(new RegisterUserUseCase.Command(
                request.email(), request.username(), request.birthday(), request.password()));
        return switch (result) {
            case RegisterUserUseCase.Registered registered -> ResponseEntity.status(HttpStatus.CREATED)
                    .body(new RegisterResponse(Long.toString(registered.userId()), registered.verificationMailSent()));
            case RegisterUserUseCase.AccountAlreadyExists exists -> ApiErrors.response(
                    ErrorCode.ACCOUNT_ALREADY_EXISTS);
            case RegisterUserUseCase.VerificationPending pending -> ApiErrors.response(ErrorCode.VERIFICATION_PENDING);
        };
    }

    @Operation(
            summary = "Sign in and receive an access credential and a refresh cookie",
            description = "The refresh credential is set as an HttpOnly, SameSite=Strict cookie scoped to the auth path.")
    @DocumentedErrors({
        ErrorCode.VALIDATION_FAILED,
        ErrorCode.MALFORMED_REQUEST,
        ErrorCode.AUTHENTICATION_FAILED,
        ErrorCode.TOO_MANY_ATTEMPTS,
        ErrorCode.UNSUPPORTED_MEDIA_TYPE,
        ErrorCode.SERVICE_UNAVAILABLE
    })
    @PostMapping("/authenticate")
    public ResponseEntity<AccessTokenResponse> authenticate(
            @Valid @RequestBody AuthenticateRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        AuthenticateUseCase.Authenticated authenticated = authenticate.handle(new AuthenticateUseCase.Command(
                request.email(),
                request.password(),
                new AuthenticateUseCase.DeviceInfo(deviceLabels.resolve(userAgent))));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, refreshCookies.issue(authenticated.refreshToken()))
                .body(new AccessTokenResponse(authenticated.accessToken()));
    }
}
