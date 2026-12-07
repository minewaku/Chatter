package com.minewaku.chatter.message.guild.internal.application;

import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.CLOCK;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.GUILD;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.MEMBER;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.NOW;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.OWNER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minewaku.chatter.message.guild.api.command.CommitGuildIconUseCase;
import com.minewaku.chatter.message.guild.api.command.DeleteGuildUseCase;
import com.minewaku.chatter.message.guild.api.command.RemoveGuildIconUseCase;
import com.minewaku.chatter.message.guild.api.command.RequestGuildIconUploadUseCase;
import com.minewaku.chatter.message.guild.api.command.SweepGuildIconsUseCase;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.exception.GuildIconRejectedException;
import com.minewaku.chatter.message.guild.api.exception.GuildIconRejectedException.Reason;
import com.minewaku.chatter.message.guild.internal.application.command.GuildCommandServices;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildUpdated;
import com.minewaku.chatter.message.guild.internal.model.GuildIconUpload;
import com.minewaku.chatter.message.message.api.command.RequestChannelPurgeUseCase;
import com.minewaku.chatter.message.shared.model.ImageId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class GuildIconServicesTest {

    private static final GuildIconPolicy POLICY = new GuildIconPolicy(
            5L * 1024 * 1024,
            1024,
            Set.of("jpg", "png", "webp"),
            Duration.ofMinutes(5),
            Duration.ofMinutes(10),
            512 * 1024,
            100,
            Duration.ofMinutes(5));
    private static final Instant EXPIRES = NOW.plus(Duration.ofMinutes(5));
    private static final Instant CLOSED = NOW.plus(Duration.ofMinutes(15));
    private static final ImageId OLD = new ImageId(UUID.fromString("00000000-0000-7000-8000-000000000001"));

    private final FakeGuildStore store = GuildFixture.store();
    private final FakeGuildIcons icons = new FakeGuildIcons();
    private final RequestChannelPurgeUseCase purge = command -> new RequestChannelPurgeUseCase.Result();
    private final GuildAccess access = new GuildAccess(store, store);
    private final GuildCommandServices services = at(CLOCK);

    @Test
    void aTicketHasItsLedgerRowWithTheTicketsLifetimeAndGrace() {
        var result = services.requestIcon(POLICY).handle(request("image/png", 1000));

        GuildIconUpload row = icons.rows.get(ImageId.of(result.imageId()));
        assertThat(row.guildId()).isEqualTo(GUILD);
        assertThat(row.expiresAt()).isEqualTo(EXPIRES);
        assertThat(row.ticketClosedAt()).isEqualTo(CLOSED);
        assertThat(row.deleteAfter()).isEqualTo(CLOSED);
        assertThat(result.method()).isEqualTo("PUT");
        assertThat(result.uploadUrl()).endsWith("/guilds/" + GUILD.value() + "/icon/" + result.imageId());
        assertThat(result.expiresAt()).isEqualTo(EXPIRES);
        assertThat(store.find(GUILD).orElseThrow().icon()).isNull();
    }

    @Test
    void aTicketIsRefusedForAnotherTypeOrASizeOutOfRange() {
        var service = services.requestIcon(POLICY);

        assertRejected(() -> service.handle(request("image/gif", 1000)), Reason.FORMAT_NOT_ALLOWED);
        assertRejected(() -> service.handle(request(null, 1000)), Reason.FORMAT_NOT_ALLOWED);
        assertRejected(() -> service.handle(request("image/png", 0)), Reason.FILE_TOO_LARGE);
        assertRejected(() -> service.handle(request("image/png", 5L * 1024 * 1024 + 1)), Reason.FILE_TOO_LARGE);
        assertThat(service.handle(request(" IMAGE/JPEG ", 5L * 1024 * 1024)).imageId()).isNotNull();
        assertThat(icons.rows).hasSize(1);
    }

    @Test
    void onlyTheOwnerManagesTheIcon() {
        ImageId image = uploaded(FakeGuildIcons.png(64, 64));

        assertThatThrownBy(() -> services.requestIcon(POLICY)
                        .handle(new RequestGuildIconUploadUseCase.Command(MEMBER.value(), GUILD.value(), "image/png", 1)))
                .isInstanceOf(GuildAccessDeniedException.class);
        assertThatThrownBy(() -> services.commitIcon(POLICY).handle(commit(MEMBER.value(), image.value().toString())))
                .isInstanceOf(GuildAccessDeniedException.class);
        assertThatThrownBy(() -> services.removeIcon()
                        .handle(new RemoveGuildIconUseCase.Command(MEMBER.value(), GUILD.value())))
                .isInstanceOf(GuildAccessDeniedException.class);
        assertThat(icons.rows).hasSize(1);
        assertThat(icons.readLimits).isEmpty();
    }

    @Test
    void committingMakesTheUploadTheIconAndEndsTheGuildsOtherTickets() {
        ImageId image = uploaded(FakeGuildIcons.png(512, 512));
        ImageId other = ticket();

        var result = services.commitIcon(POLICY).handle(commit(OWNER.value(), image.value().toString()));

        assertThat(result.applied()).isTrue();
        assertThat(result.guild().iconId()).isEqualTo(image.value().toString());
        assertThat(store.find(GUILD).orElseThrow().icon()).isEqualTo(image);
        assertThat(icons.readLimits).containsExactly(512 * 1024);
        GuildIconUpload current = icons.rows.get(image);
        assertThat(current.isPending()).isFalse();
        assertThat(current.deleteAfter()).isEqualTo(CLOSED);
        assertThat(icons.rows.get(other).isPending()).isFalse();
        assertThat(store.events).singleElement().isInstanceOfSatisfying(GuildUpdated.class, event -> assertThat(
                        event.guild().icon())
                .isEqualTo(image));
    }

    @Test
    void replacingAnIconRetiresTheFormerOneAtOnceWhenItsTicketIsLongClosed() {
        withIcon(OLD);
        ImageId image = uploaded(FakeGuildIcons.png(64, 64));

        services.commitIcon(POLICY).handle(commit(OWNER.value(), image.value().toString()));

        GuildIconUpload retired = icons.rows.get(OLD);
        assertThat(retired.deleteAfter()).isEqualTo(NOW);
        assertThat(retired.ticketClosedAt()).isNull();
        assertThat(retired.isPending()).isFalse();
    }

    @Test
    void repeatingACommitAnswersTheSameAndAnnouncesNothing() {
        ImageId image = uploaded(FakeGuildIcons.png(64, 64));
        services.commitIcon(POLICY).handle(commit(OWNER.value(), image.value().toString()));
        store.events.clear();

        var again = services.commitIcon(POLICY).handle(commit(OWNER.value(), image.value().toString()));

        assertThat(again.applied()).isFalse();
        assertThat(again.guild().iconId()).isEqualTo(image.value().toString());
        assertThat(store.events).isEmpty();
    }

    @Test
    void aCommitWithoutAPendingTicketIsNotFound() {
        var service = services.commitIcon(POLICY);
        ImageId elsewhere = uploaded(FakeGuildIcons.png(64, 64));
        services.commitIcon(POLICY).handle(commit(OWNER.value(), elsewhere.value().toString()));
        ImageId discarded = ticket();
        icons.discard(discarded);

        assertRejected(() -> service.handle(commit(OWNER.value(), "not-a-uuid")), Reason.UPLOAD_NOT_FOUND);
        assertRejected(() -> service.handle(commit(OWNER.value(), null)), Reason.UPLOAD_NOT_FOUND);
        assertRejected(
                () -> service.handle(commit(OWNER.value(), UUID.randomUUID().toString())), Reason.UPLOAD_NOT_FOUND);
        assertRejected(
                () -> service.handle(commit(OWNER.value(), discarded.value().toString())), Reason.UPLOAD_NOT_FOUND);
    }

    @Test
    void anExpiredTicketCannotBeCommitted() {
        ImageId image = uploaded(FakeGuildIcons.png(64, 64));

        assertRejected(
                () -> at(Clock.fixed(EXPIRES, ZoneOffset.UTC))
                        .commitIcon(POLICY)
                        .handle(commit(OWNER.value(), image.value().toString())),
                Reason.UPLOAD_EXPIRED);
        assertThat(store.find(GUILD).orElseThrow().icon()).isNull();
    }

    @Test
    void aCommitBeforeTheFileArrivedLeavesTheTicketPending() {
        ImageId image = ticket();

        assertRejected(
                () -> services.commitIcon(POLICY).handle(commit(OWNER.value(), image.value().toString())),
                Reason.UPLOAD_INCOMPLETE);
        assertThat(icons.rows.get(image).isPending()).isTrue();
    }

    @Test
    void aFileThatIsNotAnAllowedImageIsRefusedAndLeftForTheSweeper() {
        assertRefusedFile(new byte[] {1, 2, 3, 4}, Reason.UNREADABLE_IMAGE);
        assertRefusedFile(FakeGuildIcons.png(1025, 10), Reason.DIMENSIONS_NOT_ALLOWED);
        assertRefusedFile(FakeGuildIcons.gif(10, 10), Reason.FORMAT_NOT_ALLOWED);
        assertThat(store.find(GUILD).orElseThrow().icon()).isNull();
        assertThat(store.events).isEmpty();
    }

    @Test
    void removingTheIconRetiresItAndAnnouncesTheChange() {
        withIcon(OLD);

        var result = services.removeIcon().handle(new RemoveGuildIconUseCase.Command(OWNER.value(), GUILD.value()));

        assertThat(result.removed()).isTrue();
        assertThat(store.find(GUILD).orElseThrow().icon()).isNull();
        assertThat(icons.rows.get(OLD).deleteAfter()).isEqualTo(NOW);
        assertThat(store.events).singleElement().isInstanceOf(GuildUpdated.class);
    }

    @Test
    void removingWhenThereIsNoIconChangesNothing() {
        var result = services.removeIcon().handle(new RemoveGuildIconUseCase.Command(OWNER.value(), GUILD.value()));

        assertThat(result.removed()).isFalse();
        assertThat(icons.rows).isEmpty();
        assertThat(store.events).isEmpty();
    }

    @Test
    void anIconRemovedWhileItsTicketIsOpenIsNotDueBeforeTheTicketCloses() {
        ImageId image = uploaded(FakeGuildIcons.png(64, 64));
        services.commitIcon(POLICY).handle(commit(OWNER.value(), image.value().toString()));

        services.removeIcon().handle(new RemoveGuildIconUseCase.Command(OWNER.value(), GUILD.value()));

        assertThat(icons.rows.get(image).deleteAfter()).isEqualTo(CLOSED);
        assertThat(sweepAt(CLOSED.minusSeconds(1)).deleted()).isZero();
        assertThat(sweepAt(CLOSED).deleted()).isEqualTo(1);
        assertThat(icons.files).doesNotContainKey(image);
    }

    @Test
    void theSweeperDeletesDueFilesAndKeepsTheCurrentIcon() {
        withIcon(OLD);
        icons.files.put(OLD, FakeGuildIcons.png(64, 64));
        ImageId image = uploaded(FakeGuildIcons.png(64, 64));
        ImageId unused = uploaded(FakeGuildIcons.png(64, 64));
        services.commitIcon(POLICY).handle(commit(OWNER.value(), image.value().toString()));

        var first = sweepAt(NOW);

        assertThat(first).isEqualTo(new SweepGuildIconsUseCase.Result(1, 0, 0));
        assertThat(icons.deletedFiles).containsExactly(OLD);

        var second = sweepAt(CLOSED);

        assertThat(second).isEqualTo(new SweepGuildIconsUseCase.Result(1, 1, 0));
        assertThat(icons.deletedFiles).containsExactly(OLD, unused);
        assertThat(icons.files).containsKey(image);
        assertThat(icons.rows).isEmpty();
    }

    @Test
    void deletingTheGuildLeavesEveryIconFileToTheSweeper() {
        ImageId image = uploaded(FakeGuildIcons.png(64, 64));
        services.commitIcon(POLICY).handle(commit(OWNER.value(), image.value().toString()));
        ImageId pending = ticket();

        services.deleteGuild().handle(new DeleteGuildUseCase.Command(OWNER.value(), GUILD.value()));

        assertThat(icons.rows.get(pending).isPending()).isFalse();
        assertThat(icons.rows.get(image).deleteAfter()).isEqualTo(CLOSED);
        assertThat(sweepAt(CLOSED)).isEqualTo(new SweepGuildIconsUseCase.Result(2, 0, 0));
        assertThat(icons.deletedFiles).containsExactlyInAnyOrder(image, pending);
    }

    @Test
    void aFailedDeleteIsPostponedAndDoesNotHoldUpTheRest() {
        withIcon(OLD);
        services.removeIcon().handle(new RemoveGuildIconUseCase.Command(OWNER.value(), GUILD.value()));
        ImageId other = new ImageId(UUID.fromString("00000000-0000-7000-8000-000000000002"));
        icons.retire(GUILD, other, NOW);
        icons.failingDeletes.add(OLD);

        var result = sweepAt(NOW);

        assertThat(result).isEqualTo(new SweepGuildIconsUseCase.Result(1, 0, 1));
        assertThat(icons.deletedFiles).containsExactly(other);
        assertThat(icons.rows.get(OLD).deleteAfter()).isEqualTo(NOW.plus(Duration.ofMinutes(5)));
    }

    private GuildCommandServices at(Clock clock) {
        return new GuildCommandServices(access, store, icons, purge, store::nextId, clock);
    }

    private SweepGuildIconsUseCase.Result sweepAt(Instant now) {
        return services.sweepIcons(POLICY, Clock.fixed(now, ZoneOffset.UTC)).handle(new SweepGuildIconsUseCase.Command());
    }

    private void withIcon(ImageId icon) {
        Guild guild = store.find(GUILD).orElseThrow();
        store.update(guild.withIcon(icon));
    }

    private ImageId ticket() {
        return ImageId.of(services.requestIcon(POLICY).handle(request("image/png", 1000)).imageId());
    }

    private ImageId uploaded(byte[] head) {
        ImageId image = ticket();
        icons.files.put(image, head);
        return image;
    }

    private void assertRefusedFile(byte[] head, Reason reason) {
        ImageId image = uploaded(head);
        assertRejected(
                () -> services.commitIcon(POLICY).handle(commit(OWNER.value(), image.value().toString())), reason);
        GuildIconUpload row = icons.rows.get(image);
        assertThat(row.isPending()).isFalse();
        assertThat(row.deleteAfter()).isEqualTo(CLOSED);
    }

    private static RequestGuildIconUploadUseCase.Command request(String contentType, long size) {
        return new RequestGuildIconUploadUseCase.Command(OWNER.value(), GUILD.value(), contentType, size);
    }

    private static CommitGuildIconUseCase.Command commit(long userId, String imageId) {
        return new CommitGuildIconUseCase.Command(userId, GUILD.value(), imageId);
    }

    private static void assertRejected(ThrowingCallable call, Reason reason) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        GuildIconRejectedException.class, e -> assertThat(e.reason()).isEqualTo(reason));
    }
}
