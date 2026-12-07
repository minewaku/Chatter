package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.guild.api.view.InviteView;
import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/**
 * Creates an invite to a guild; owner only. {@code maxUses} is 1 to 1000, or null for no limit; {@code expiresInSeconds}
 * is 60 seconds to 30 days, or null for an invite that never expires.
 */
public interface CreateInviteUseCase extends UseCaseHandler<CreateInviteUseCase.Command, CreateInviteUseCase.Result> {

    int MAX_USES = 1000;
    long MIN_EXPIRES_IN_SECONDS = 60;
    long MAX_EXPIRES_IN_SECONDS = 30L * 24 * 60 * 60;

    record Command(long userId, long guildId, Integer maxUses, Long expiresInSeconds) {}

    record Result(InviteView invite) {}
}
