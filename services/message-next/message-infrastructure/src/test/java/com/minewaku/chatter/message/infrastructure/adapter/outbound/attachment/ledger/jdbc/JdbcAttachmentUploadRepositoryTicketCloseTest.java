package com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.ledger.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.AttachmentId;
import com.minewaku.chatter.message.message.internal.model.AttachmentUpload;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.UploadState;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * A signed upload address cannot be revoked, so no ledger row may become due, or be removed, before its ticket is
 * closed: otherwise the file could be deleted and uploaded again with nothing left to know about it.
 */
class JdbcAttachmentUploadRepositoryTicketCloseTest {

    private static final Duration TICKET = Duration.ofMinutes(15);
    private static final Duration GRACE = Duration.ofMinutes(10);
    private static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");
    private static final Instant TICKET_CLOSED = T0.plus(TICKET).plus(GRACE);
    private static final ChannelId CHANNEL = ChannelId.of(42);
    private static final UserId OWNER = UserId.of(7);
    private static final MessageId MESSAGE = MessageId.of(1001);

    private static PostgreSQLContainer postgres;
    private static JdbcClient jdbc;
    private JdbcAttachmentUploadRepository uploads;

    @BeforeAll
    static void startDatabase() {
        postgres = new PostgreSQLContainer("postgres:17");
        postgres.start();
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUser(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());
        Flyway.configure().dataSource(dataSource).load().migrate();
        jdbc = JdbcClient.create(dataSource);
    }

    @AfterAll
    static void stopDatabase() {
        postgres.stop();
    }

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM attachment_upload").update();
        uploads = new JdbcAttachmentUploadRepository(jdbc);
    }

    @Test
    void aDiscardedFileStaysUntilItsTicketIsClosed() {
        AttachmentUpload pending = issue();
        uploads.insertAll(List.of(pending));

        uploads.discard(pending.id());

        AttachmentUpload discarded = uploads.find(OWNER, pending.id()).orElseThrow();
        assertThat(discarded.state()).isEqualTo(UploadState.DISCARDED);
        assertThat(discarded.deleteAfter()).isEqualTo(TICKET_CLOSED);
        assertThat(uploads.lockNextDue(T0.plus(Duration.ofMinutes(3)))).isEmpty();
    }

    @Test
    void aClaimIsNotDueBeforeItsTicketIsClosed() {
        AttachmentUpload uploaded = uploaded();
        Instant sentAt = T0.plus(Duration.ofMinutes(3));

        List<AttachmentUpload> claimed =
                uploads.claim(OWNER, CHANNEL, Set.of(uploaded.id()), MESSAGE, sentAt, sentAt.plus(GRACE));

        assertThat(claimed).singleElement().satisfies(row -> {
            assertThat(row.state()).isEqualTo(UploadState.CLAIMED);
            assertThat(row.deleteAfter()).isEqualTo(TICKET_CLOSED); // not sentAt + grace, which is earlier
        });
    }

    @Test
    void aSentFileKeepsItsRowWhileTheTicketIsOpen() {
        AttachmentUpload uploaded = uploaded();
        Instant sentAt = T0.plus(Duration.ofMinutes(3));
        uploads.claim(OWNER, CHANNEL, Set.of(uploaded.id()), MESSAGE, sentAt, sentAt.plus(GRACE));

        uploads.deleteClaimed(MESSAGE, Set.of(uploaded.id()), sentAt);
        assertThat(uploads.find(OWNER, uploaded.id())).isPresent();

        uploads.deleteClaimed(MESSAGE, Set.of(uploaded.id()), TICKET_CLOSED);
        assertThat(uploads.find(OWNER, uploaded.id())).isEmpty();
    }

    @Test
    void releasingARowStillThereKeepsItsTicketClose() {
        AttachmentUpload uploaded = uploaded();
        Instant sentAt = T0.plus(Duration.ofMinutes(3));
        uploads.claim(OWNER, CHANNEL, Set.of(uploaded.id()), MESSAGE, sentAt, sentAt.plus(GRACE));
        uploads.deleteClaimed(MESSAGE, Set.of(uploaded.id()), sentAt);
        Instant deletedAt = T0.plus(Duration.ofMinutes(4));

        uploads.release(List.of(AttachmentUpload.releasing(
                CHANNEL, OWNER, uploaded.attachment(), MESSAGE, deletedAt, GRACE)));

        AttachmentUpload releasing = uploads.find(OWNER, uploaded.id()).orElseThrow();
        assertThat(releasing.state()).isEqualTo(UploadState.RELEASING);
        assertThat(releasing.ticketClosedAt()).isEqualTo(TICKET_CLOSED);
        assertThat(releasing.deleteAfter()).isEqualTo(TICKET_CLOSED); // not deletedAt + grace, which is earlier
    }

    @Test
    void releasingAfterTheRowIsGoneIsDueAfterTheGrace() {
        Attachment attachment = attachment();
        Instant deletedAt = TICKET_CLOSED.plus(Duration.ofHours(1));

        uploads.release(List.of(AttachmentUpload.releasing(CHANNEL, OWNER, attachment, MESSAGE, deletedAt, GRACE)));

        AttachmentUpload releasing = uploads.find(OWNER, attachment.id()).orElseThrow();
        assertThat(releasing.ticketClosedAt()).isNull();
        assertThat(releasing.deleteAfter()).isEqualTo(deletedAt.plus(GRACE));
    }

    @Test
    void aPostponedRowIsNeverDueBeforeItsTicketIsClosed() {
        AttachmentUpload pending = issue();
        uploads.insertAll(List.of(pending));

        uploads.postpone(pending.id(), T0.plus(Duration.ofMinutes(1)));

        assertThat(uploads.find(OWNER, pending.id()).orElseThrow().deleteAfter()).isEqualTo(TICKET_CLOSED);
    }

    @Test
    void theLatestTicketCloseOfAChannelIsKnown() {
        assertThat(uploads.latestTicketClose(CHANNEL)).isEmpty();
        AttachmentUpload early = issue();
        AttachmentUpload late = AttachmentUpload.issue(
                CHANNEL, OWNER, attachment(), T0.plus(Duration.ofMinutes(5)), TICKET, GRACE);
        uploads.insertAll(List.of(early, late));

        assertThat(uploads.latestTicketClose(CHANNEL)).contains(TICKET_CLOSED.plus(Duration.ofMinutes(5)));
        assertThat(uploads.latestTicketClose(ChannelId.of(43))).isEmpty();
    }

    private AttachmentUpload issue() {
        return AttachmentUpload.issue(CHANNEL, OWNER, attachment(), T0, TICKET, GRACE);
    }

    /** A completed upload, its ticket still open. */
    private AttachmentUpload uploaded() {
        AttachmentUpload pending = issue();
        uploads.insertAll(List.of(pending));
        Instant expiresAt = T0.plus(Duration.ofHours(6));
        assertThat(uploads.markUploaded(OWNER, pending.attachment(), expiresAt, expiresAt.plus(GRACE)))
                .isTrue();
        return uploads.find(OWNER, pending.id()).orElseThrow();
    }

    private static Attachment attachment() {
        return new Attachment(new AttachmentId(UUID.randomUUID()), "cat.png", "image/png", 1024, 10, 10);
    }
}
