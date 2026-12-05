package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/**
 * Makes an uploaded file the guild's icon; owner only. Repeating a commit that went through answers the same with
 * {@code applied} false.
 */
public interface CommitGuildIconUseCase
        extends UseCaseHandler<CommitGuildIconUseCase.Command, CommitGuildIconUseCase.Result> {

    record Command(long userId, long guildId, String imageId) {}

    record Result(GuildView guild, boolean applied) {}
}
