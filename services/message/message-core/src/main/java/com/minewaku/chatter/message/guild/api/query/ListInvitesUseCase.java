package com.minewaku.chatter.message.guild.api.query;

import com.minewaku.chatter.message.guild.api.view.InviteView;
import com.minewaku.chatter.message.shared.handler.UseCaseHandler;
import java.util.List;

/** The invites of a guild, newest first, expired and used-up ones included; owner only. */
public interface ListInvitesUseCase extends UseCaseHandler<ListInvitesUseCase.Query, ListInvitesUseCase.Result> {

    record Query(long userId, long guildId) {}

    record Result(List<InviteView> invites) {}
}
