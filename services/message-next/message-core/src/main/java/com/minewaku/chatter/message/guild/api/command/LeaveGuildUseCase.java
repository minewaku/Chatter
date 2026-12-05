package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** The caller leaves a guild. The owner cannot: {@code OwnerCannotLeaveException}. */
public interface LeaveGuildUseCase extends UseCaseHandler<LeaveGuildUseCase.Command, LeaveGuildUseCase.Result> {

    record Command(long userId, long guildId) {}

    record Result() {}
}
