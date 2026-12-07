package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/**
 * Joins the guild of an invite and returns it. Joining while already a member changes nothing and counts no use
 * ({@code joined} false). An unknown code is {@code InviteNotFoundException}, an expired or used-up one
 * {@code InviteUnusableException}, a banned user {@code GuildAccessDeniedException}.
 */
public interface JoinByInviteUseCase extends UseCaseHandler<JoinByInviteUseCase.Command, JoinByInviteUseCase.Result> {

    record Command(long userId, String code) {}

    record Result(GuildView guild, boolean joined) {}
}
