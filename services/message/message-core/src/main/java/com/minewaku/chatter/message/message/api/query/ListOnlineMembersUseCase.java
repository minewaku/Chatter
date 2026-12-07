package com.minewaku.chatter.message.message.api.query;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;
import java.util.List;

/**
 * The members of a guild who have a live realtime session now; members only. A client reads it when it opens a guild
 * and follows {@code PRESENCE_UPDATE} afterwards.
 */
public interface ListOnlineMembersUseCase
        extends UseCaseHandler<ListOnlineMembersUseCase.Query, ListOnlineMembersUseCase.Result> {

    record Query(long userId, long guildId) {}

    /** By user id. */
    record Result(List<Long> onlineUserIds) {}
}
