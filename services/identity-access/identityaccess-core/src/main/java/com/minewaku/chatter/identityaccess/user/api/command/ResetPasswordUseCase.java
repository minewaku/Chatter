package com.minewaku.chatter.identityaccess.user.api.command;

import com.minewaku.chatter.identityaccess.shared.handler.UseCaseHandler;

public interface ResetPasswordUseCase extends UseCaseHandler<ResetPasswordUseCase.Command, ResetPasswordUseCase.Result> {

    record Command(String token, String newPassword) {}

    /** {@code reset} is false when the token is unknown, expired, used, or no longer fits the account. */
    record Result(boolean reset) {}
}
