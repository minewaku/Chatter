package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Hands the guild to another current member; owner only. The old owner stays a plain member. */
public interface TransferOwnershipUseCase extends UseCaseHandler<TransferOwnershipUseCase.Command, TransferOwnershipUseCase.Result> {

    record Command(long userId, long guildId, long newOwnerId) {}

    record Result() {}
}
