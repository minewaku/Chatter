package com.minewaku.chatter.profile.profile.internal.application.query;

import com.minewaku.chatter.profile.profile.api.exception.InvalidProfileValueException;
import com.minewaku.chatter.profile.profile.api.query.GetProfilesUseCase;
import com.minewaku.chatter.profile.profile.internal.model.UserId;
import com.minewaku.chatter.profile.profile.internal.port.query.ProfileQueryRepository;
import com.minewaku.chatter.profile.profile.internal.port.query.ProfileQueryRepository.ProfileView;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads up to {@link #MAX_USER_IDS} profiles in one query. Like the single read, a user who never saved a profile gets
 * the defaults, so every distinct id asked for has exactly one result.
 */
@Service
@Transactional(readOnly = true)
public class GetProfilesService implements GetProfilesUseCase {

    private final ProfileQueryRepository profiles;

    public GetProfilesService(ProfileQueryRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    public Result handle(Query query) {
        List<UserId> userIds = query.userIds().stream().distinct().map(UserId::of).toList();
        if (userIds.isEmpty() || userIds.size() > MAX_USER_IDS) {
            throw new InvalidProfileValueException(
                    "ids", "ids_count", "The ids must name 1 to " + MAX_USER_IDS + " users.");
        }
        Map<Long, ProfileView> stored = profiles.findByUserIds(userIds).stream()
                .collect(Collectors.toMap(ProfileView::userId, Function.identity()));
        return new Result(userIds.stream()
                .map(id -> stored.getOrDefault(id.value(), ProfileView.defaultsFor(id.value())))
                .map(ProfileResults::of)
                .toList());
    }
}
