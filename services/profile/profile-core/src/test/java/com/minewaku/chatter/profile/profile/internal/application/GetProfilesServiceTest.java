package com.minewaku.chatter.profile.profile.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minewaku.chatter.profile.profile.api.exception.InvalidProfileValueException;
import com.minewaku.chatter.profile.profile.api.query.GetProfileUseCase;
import com.minewaku.chatter.profile.profile.api.query.GetProfilesUseCase;
import com.minewaku.chatter.profile.profile.internal.application.fakes.FakeProfileStore;
import com.minewaku.chatter.profile.profile.internal.application.fakes.ImageIds;
import com.minewaku.chatter.profile.profile.internal.application.query.GetProfilesService;
import com.minewaku.chatter.profile.profile.internal.model.Bio;
import com.minewaku.chatter.profile.profile.internal.model.DisplayName;
import com.minewaku.chatter.profile.profile.internal.model.Profile;
import com.minewaku.chatter.profile.profile.internal.model.UserId;
import java.time.Instant;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class GetProfilesServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-01T10:00:00Z");

    private final FakeProfileStore store = new FakeProfileStore();
    private final GetProfilesService service = new GetProfilesService(store);

    private void saved(long userId, String name) {
        store.rows.put(
                userId,
                new Profile(UserId.of(userId), DisplayName.of(name), Bio.of(""), ImageIds.at(1), null, NOW, NOW));
    }

    private List<GetProfileUseCase.Result> read(Long... userIds) {
        return service.handle(new GetProfilesUseCase.Query(List.of(userIds))).profiles();
    }

    @Test
    void returnsOneResultPerIdInTheOrderAskedWithDefaultsForTheUnsaved() {
        saved(7, "Seven");
        saved(3, "Three");

        List<GetProfileUseCase.Result> results = read(3L, 42L, 7L);

        assertThat(results).extracting(GetProfileUseCase.Result::userId).containsExactly(3L, 42L, 7L);
        assertThat(results).extracting(GetProfileUseCase.Result::displayName).containsExactly("Three", "", "Seven");
        assertThat(results.get(1).avatar()).isNull();
        assertThat(results.get(1).createdAt()).isNull();
        assertThat(results.get(2).avatar())
                .isEqualTo(new GetProfileUseCase.ImageResult(
                        ImageIds.at(1).value().toString(), "profiles/7/avatar/" + ImageIds.at(1).value()));
        assertThat(store.batchReads).isEqualTo(1);
    }

    @Test
    void aRepeatedIdIsReadOnceAndKeepsItsFirstPlace() {
        saved(7, "Seven");

        List<GetProfileUseCase.Result> results = read(7L, 3L, 7L);

        assertThat(results).extracting(GetProfileUseCase.Result::userId).containsExactly(7L, 3L);
    }

    @Test
    void theLimitCountsDistinctIds() {
        List<Long> hundred = LongStream.rangeClosed(1, GetProfilesUseCase.MAX_USER_IDS).boxed().toList();
        List<Long> hundredWithRepeats = new java.util.ArrayList<>(hundred);
        hundredWithRepeats.addAll(hundred);

        assertThat(service.handle(new GetProfilesUseCase.Query(hundredWithRepeats)).profiles())
                .hasSize(GetProfilesUseCase.MAX_USER_IDS);
    }

    @Test
    void moreThanTheLimitIsRefusedBeforeAnyRead() {
        List<Long> tooMany = LongStream.rangeClosed(1, GetProfilesUseCase.MAX_USER_IDS + 1)
                .boxed()
                .toList();

        assertThatThrownBy(() -> service.handle(new GetProfilesUseCase.Query(tooMany)))
                .isInstanceOf(InvalidProfileValueException.class)
                .hasMessage("The ids must name 1 to 100 users.")
                .satisfies(e -> assertThat(((InvalidProfileValueException) e).field()).isEqualTo("ids"));
        assertThat(store.batchReads).isZero();
    }

    @Test
    void noIdsIsRefused() {
        assertThatThrownBy(() -> service.handle(new GetProfilesUseCase.Query(List.of())))
                .isInstanceOf(InvalidProfileValueException.class);
        assertThat(store.batchReads).isZero();
    }
}
