package com.minewaku.chatter.profile.profile.internal.application.query;

import com.minewaku.chatter.profile.profile.api.query.GetProfileUseCase;
import com.minewaku.chatter.profile.profile.internal.model.UserId;
import com.minewaku.chatter.profile.profile.internal.port.query.ProfileQueryRepository;
import com.minewaku.chatter.profile.profile.internal.port.query.ProfileQueryRepository.ProfileView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads a profile; a user who never saved one gets the defaults, never an absence. Images come back as an id and a
 * relative path: turning that into an address is not the core's job.
 */
@Service
@Transactional(readOnly = true)
public class GetProfileService implements GetProfileUseCase {

    private final ProfileQueryRepository profiles;

    public GetProfileService(ProfileQueryRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    public Result handle(Query query) {
        UserId userId = UserId.of(query.userId());
        return ProfileResults.of(
                profiles.findByUserId(userId).orElseGet(() -> ProfileView.defaultsFor(userId.value())));
    }
}
