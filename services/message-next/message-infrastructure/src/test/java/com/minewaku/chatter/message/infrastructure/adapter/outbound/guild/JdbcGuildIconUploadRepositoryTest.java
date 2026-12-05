package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minewaku.chatter.message.guild.internal.model.GuildIconUpload;
import com.minewaku.chatter.message.guild.internal.port.GuildIconUploadRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.ImageId;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** The guild icon ledger (research R18): no statement makes a row due before its ticket is closed. */
@SpringJUnitConfig(GuildJdbcTestSupport.Config.class)
class JdbcGuildIconUploadRepositoryTest extends GuildJdbcTestSupport {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final Duration LIFETIME = Duration.ofMinutes(5);
    private static final Duration GRACE = Duration.ofMinutes(10);
    private static final Instant CLOSED = T0.plus(LIFETIME).plus(GRACE);
    private static final GuildId GUILD = GuildId.of(1);
    private static final GuildId OTHER_GUILD = GuildId.of(2);

    @Autowired
    private GuildIconUploadRepository uploads;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TransactionTemplate transaction;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM guild_icon_upload").update();
    }

    @Test
    void aTicketIsPendingOnlyForItsOwnGuildAndOutlivesAnyGuildRow() {
        GuildIconUpload upload = issue(GUILD);

        assertThat(uploads.findPending(GUILD, upload.imageId())).contains(upload);
        assertThat(uploads.findPending(OTHER_GUILD, upload.imageId())).isEmpty();
        Optional<GuildIconUpload> locked = transaction.execute(status -> uploads.lockPending(GUILD, upload.imageId()));
        assertThat(locked).contains(upload);
    }

    @Test
    void lockingNeedsATransaction() {
        GuildIconUpload upload = issue(GUILD);

        assertThatThrownBy(() -> uploads.lockPending(GUILD, upload.imageId()))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> uploads.lockNextDue(CLOSED)).isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void theCurrentIconStopsBeingPendingAndStaysUntilItsTicketCloses() {
        GuildIconUpload upload = issue(GUILD);

        uploads.markCurrent(upload.imageId());

        assertThat(uploads.findPending(GUILD, upload.imageId())).isEmpty();
        assertThat(row(upload.imageId())).isEqualTo(new GuildIconUpload(
                upload.imageId(), GUILD, null, CLOSED, CLOSED));
    }

    @Test
    void discardingEndsOnlyThePendingTicketsOfThatGuild() {
        GuildIconUpload one = issue(GUILD);
        GuildIconUpload two = issue(GUILD);
        GuildIconUpload elsewhere = issue(OTHER_GUILD);
        GuildIconUpload refused = issue(OTHER_GUILD);

        uploads.discardPendingOf(GUILD);
        uploads.discard(refused.imageId());

        assertThat(row(one.imageId()).isPending()).isFalse();
        assertThat(row(two.imageId()).isPending()).isFalse();
        assertThat(row(elsewhere.imageId()).isPending()).isTrue();
        assertThat(row(refused.imageId()).isPending()).isFalse();
        assertThat(row(one.imageId()).deleteAfter()).isEqualTo(CLOSED);
    }

    @Test
    void retiringAnIconWithoutARowMakesItDueAtOnce() {
        ImageId image = new ImageId(UUID.randomUUID());

        uploads.retire(GUILD, image, T0);

        assertThat(row(image)).isEqualTo(new GuildIconUpload(image, GUILD, null, null, T0));
    }

    @Test
    void retiringAnIconWhoseTicketIsOpenWaitsForTheTicketToClose() {
        GuildIconUpload upload = issue(GUILD);
        uploads.markCurrent(upload.imageId());

        uploads.retire(GUILD, upload.imageId(), T0.plusSeconds(1));
        assertThat(row(upload.imageId()).deleteAfter()).isEqualTo(CLOSED);

        Instant later = CLOSED.plusSeconds(30);
        uploads.retire(GUILD, upload.imageId(), later);
        assertThat(row(upload.imageId()).deleteAfter()).isEqualTo(later);
    }

    @Test
    void postponingNeverMovesARowBeforeItsTicketCloses() {
        GuildIconUpload upload = issue(GUILD);
        ImageId retired = new ImageId(UUID.randomUUID());
        uploads.retire(GUILD, retired, T0);

        uploads.postpone(upload.imageId(), T0.plusSeconds(1));
        uploads.postpone(retired, T0.plusSeconds(1));

        assertThat(row(upload.imageId()).deleteAfter()).isEqualTo(CLOSED);
        assertThat(row(retired).deleteAfter()).isEqualTo(T0.plusSeconds(1));
    }

    @Test
    void theDatabaseRefusesARowDueBeforeItsTicketCloses() {
        assertThatThrownBy(() -> jdbc.sql("""
                        INSERT INTO guild_icon_upload
                            (image_id, guild_id, expires_at, ticket_closed_at, delete_after, created_at)
                        VALUES (gen_random_uuid(), 1, NULL, now(), now() - interval '1 second', now())
                        """)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theOldestDueRowComesFirstAndALockedRowIsSkipped() {
        ImageId older = new ImageId(UUID.randomUUID());
        ImageId newer = new ImageId(UUID.randomUUID());
        ImageId notDue = new ImageId(UUID.randomUUID());
        uploads.retire(GUILD, newer, T0.plusSeconds(2));
        uploads.retire(GUILD, older, T0.plusSeconds(1));
        uploads.retire(GUILD, notDue, T0.plusSeconds(60));
        Instant now = T0.plusSeconds(10);

        transaction.executeWithoutResult(status -> {
            assertThat(uploads.lockNextDue(now)).map(GuildIconUpload::imageId).contains(older);
            Optional<GuildIconUpload> seenByAnother = CompletableFuture.supplyAsync(
                            () -> transaction.execute(other -> uploads.lockNextDue(now)))
                    .join();
            assertThat(seenByAnother).map(GuildIconUpload::imageId).contains(newer);
        });

        uploads.delete(older);
        uploads.delete(newer);
        Optional<GuildIconUpload> none = transaction.execute(status -> uploads.lockNextDue(now));
        assertThat(none).isEmpty();
    }

    private GuildIconUpload issue(GuildId guild) {
        GuildIconUpload upload = GuildIconUpload.issue(new ImageId(UUID.randomUUID()), guild, T0, LIFETIME, GRACE);
        uploads.insert(upload);
        return upload;
    }

    /** The row as stored, read without the repository. */
    private GuildIconUpload row(ImageId image) {
        return jdbc.sql("""
                        SELECT image_id, guild_id, expires_at, ticket_closed_at, delete_after
                        FROM guild_icon_upload WHERE image_id = :id
                        """)
                .param("id", image.value())
                .query((rs, n) -> new GuildIconUpload(
                        new ImageId(rs.getObject("image_id", UUID.class)),
                        GuildId.of(rs.getLong("guild_id")),
                        instant(rs.getObject("expires_at", OffsetDateTime.class)),
                        instant(rs.getObject("ticket_closed_at", OffsetDateTime.class)),
                        instant(rs.getObject("delete_after", OffsetDateTime.class))))
                .single();
    }

    private static Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }
}
