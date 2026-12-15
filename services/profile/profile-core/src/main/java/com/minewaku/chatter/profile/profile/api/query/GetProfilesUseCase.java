package com.minewaku.chatter.profile.profile.api.query;

import com.minewaku.chatter.profile.shared.handler.UseCaseHandler;
import java.util.List;

/**
 * Reads several profiles at once, for example the members of a guild. Each result has the same shape as one
 * {@link GetProfileUseCase} read.
 */
public interface GetProfilesUseCase extends UseCaseHandler<GetProfilesUseCase.Query, GetProfilesUseCase.Result> {

    /** The most distinct user ids one read may name: a page of guild members. */
    int MAX_USER_IDS = 100;

    /** {@code userIds} may repeat an id; each distinct id is read once. */
    record Query(List<Long> userIds) {}

    /** One profile per distinct id, in the order each id first appears in the query. */
    record Result(List<GetProfileUseCase.Result> profiles) {}
}
