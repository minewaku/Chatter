package com.minewaku.chatter.profile.infrastructure.adapter.outbound.profile.read.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import com.minewaku.chatter.profile.infrastructure.support.JdbcTestConfiguration;
import com.minewaku.chatter.profile.infrastructure.support.PostgreSqlTestSupport;
import com.minewaku.chatter.profile.profile.internal.model.UserId;
import com.minewaku.chatter.profile.profile.internal.port.query.ProfileQueryRepository;
import com.minewaku.chatter.profile.profile.internal.port.query.ProfileQueryRepository.ProfileView;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(JdbcTestConfiguration.class)
class JdbcProfileQueryRepositoryTest extends PostgreSqlTestSupport {

    @Autowired
    private ProfileQueryRepository queries;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void anUnknownUserHasNoRow() {
        assertThat(queries.findByUserId(UserId.of(9_000_001L))).isEmpty();
    }

    @Test
    void mapsEveryColumnOfAStoredRow() {
        Instant created = Instant.parse("2026-11-01T10:00:00Z");
        Instant updated = Instant.parse("2026-11-02T11:30:00Z");
        UUID avatar = UUID.fromString("0197aaaa-0000-7000-8000-000000000001");
        UUID banner = UUID.fromString("0197aaab-0000-7000-8000-000000000001");
        jdbc.sql("""
                        INSERT INTO profile (user_id, display_name, bio, avatar_image_id, banner_image_id, created_at, updated_at)
                        VALUES (9000002, 'Mine', 'Hello', :avatar, :banner, :created, :updated)
                        """)
                .param("avatar", avatar)
                .param("banner", banner)
                .param("created", java.sql.Timestamp.from(created))
                .param("updated", java.sql.Timestamp.from(updated))
                .update();

        Optional<ProfileView> found = queries.findByUserId(UserId.of(9_000_002L));

        assertThat(found).isPresent();
        ProfileView profile = found.get();
        assertThat(profile.userId()).isEqualTo(9_000_002L);
        assertThat(profile.displayName()).isEqualTo("Mine");
        assertThat(profile.bio()).isEqualTo("Hello");
        assertThat(profile.avatar()).isEqualTo(avatar);
        assertThat(profile.banner()).isEqualTo(banner);
        assertThat(profile.createdAt()).isEqualTo(created);
        assertThat(profile.updatedAt()).isEqualTo(updated);
    }

    @Test
    void aBatchReturnsOnlyTheStoredRowsAmongTheIds() {
        jdbc.sql("""
                        INSERT INTO profile (user_id, display_name, created_at, updated_at)
                        VALUES (9000011, 'Eleven', now(), now()), (9000012, 'Twelve', now(), now()),
                               (9000013, 'Thirteen', now(), now())
                        """)
                .update();

        List<ProfileView> found = queries.findByUserIds(
                List.of(UserId.of(9_000_011L), UserId.of(9_000_013L), UserId.of(9_000_019L)));

        assertThat(found)
                .extracting(ProfileView::userId, ProfileView::displayName)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(9_000_011L, "Eleven"),
                        org.assertj.core.groups.Tuple.tuple(9_000_013L, "Thirteen"));
    }

    @Test
    void anEmptyBatchReadsNothing() {
        assertThat(queries.findByUserIds(List.of())).isEmpty();
    }

    @Test
    void aRowWithoutImagesHasNoImages() {
        jdbc.sql("INSERT INTO profile (user_id, created_at, updated_at) VALUES (9000003, now(), now())")
                .update();

        ProfileView profile = queries.findByUserId(UserId.of(9_000_003L)).orElseThrow();

        assertThat(profile.avatar()).isNull();
        assertThat(profile.banner()).isNull();
        assertThat(profile.displayName()).isEmpty();
        assertThat(profile.bio()).isEmpty();
    }
}
