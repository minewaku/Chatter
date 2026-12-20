package com.minewaku.chatter.identityaccess.user.api.command;

import com.minewaku.chatter.identityaccess.shared.handler.UseCaseHandler;

public interface RequestPasswordResetUseCase
        extends UseCaseHandler<RequestPasswordResetUseCase.Command, RequestPasswordResetUseCase.Accepted> {

    record Command(String email) {}

    /** The answer for every well-formed address, whether or not it has an account. */
    record Accepted() {}
}
