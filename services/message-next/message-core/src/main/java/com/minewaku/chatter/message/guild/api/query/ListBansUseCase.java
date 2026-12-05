package com.minewaku.chatter.message.guild.api.query;

import com.minewaku.chatter.message.guild.api.view.BanView;
import com.minewaku.chatter.message.shared.handler.UseCaseHandler;
import java.util.List;

/** The bans of a guild, newest first; owner only. */
public interface ListBansUseCase extends UseCaseHandler<ListBansUseCase.Query, ListBansUseCase.Result> {

    record Query(long userId, long guildId) {}

    record Result(List<BanView> bans) {}
}
