package com.minewaku.chatter.profile.profile.internal.application.query;

import com.minewaku.chatter.profile.profile.api.query.GetProfileUseCase;
import com.minewaku.chatter.profile.profile.api.query.GetProfileUseCase.ImageResult;
import com.minewaku.chatter.profile.profile.internal.model.ImageId;
import com.minewaku.chatter.profile.profile.internal.model.ImagePath;
import com.minewaku.chatter.profile.profile.internal.model.ImageSlot;
import com.minewaku.chatter.profile.profile.internal.model.UserId;
import com.minewaku.chatter.profile.profile.internal.port.query.ProfileQueryRepository.ProfileView;
import java.util.UUID;

/** Turns a stored profile into what a reader gets; shared by the single and the batch read. */
final class ProfileResults {

    private ProfileResults() {}

    static GetProfileUseCase.Result of(ProfileView profile) {
        UserId userId = UserId.of(profile.userId());
        return new GetProfileUseCase.Result(
                profile.userId(),
                profile.displayName(),
                profile.bio(),
                imageOf(userId, ImageSlot.AVATAR, profile.avatar()),
                imageOf(userId, ImageSlot.BANNER, profile.banner()),
                profile.createdAt(),
                profile.updatedAt());
    }

    private static ImageResult imageOf(UserId userId, ImageSlot slot, UUID id) {
        return id == null ? null : new ImageResult(id.toString(), ImagePath.of(userId, slot, new ImageId(id)));
    }
}
