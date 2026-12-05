package com.minewaku.chatter.message.guild.api.query;

import com.minewaku.chatter.message.guild.api.view.MemberView;
import com.minewaku.chatter.message.shared.handler.UseCaseHandler;
import java.util.List;

/**
 * A page of a guild's members ordered by user id, starting after the user id {@code after} (null for the first page);
 * members only. {@code limit} is 1 to {@link #MAX_LIMIT}, null for {@link #DEFAULT_LIMIT}.
 */
public interface ListMembersUseCase extends UseCaseHandler<ListMembersUseCase.Query, ListMembersUseCase.Result> {

    int DEFAULT_LIMIT = 100;
    int MAX_LIMIT = 1000;

    record Query(long userId, long guildId, Long after, Integer limit) {}

    /** Shorter than the limit when there are no more members. */
    record Result(List<MemberView> members) {}
}
