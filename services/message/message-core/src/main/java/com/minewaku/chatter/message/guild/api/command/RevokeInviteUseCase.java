package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Deletes an invite; owner of its guild only. An unknown code is {@code InviteNotFoundException}. */
public interface RevokeInviteUseCase extends UseCaseHandler<RevokeInviteUseCase.Command, RevokeInviteUseCase.Result> {

    record Command(long userId, String code) {}

    record Result() {}
}
