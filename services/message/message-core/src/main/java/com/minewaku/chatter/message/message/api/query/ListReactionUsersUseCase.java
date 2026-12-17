package com.minewaku.chatter.message.message.api.query;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;
import java.util.List;

/** Who reacted to a message with one emoji, by user id, for members of the guild. */
public interface ListReactionUsersUseCase
        extends UseCaseHandler<ListReactionUsersUseCase.Query, ListReactionUsersUseCase.Result> {

    int DEFAULT_LIMIT = 25;
    int MAX_LIMIT = 100;

    /** {@code after} is a user id to page from, null for the first page; {@code limit} null means the default. */
    record Query(long userId, long channelId, long messageId, String emoji, Long after, Integer limit) {}

    /** Ascending. Shorter than the limit when there are no more. */
    record Result(List<Long> userIds) {}
}
