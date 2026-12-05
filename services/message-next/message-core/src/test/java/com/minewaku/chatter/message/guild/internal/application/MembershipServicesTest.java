package com.minewaku.chatter.message.guild.internal.application;

import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.CLOCK;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.GUILD;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.MEMBER;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.NOW;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.OWNER;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.STRANGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minewaku.chatter.message.guild.api.command.BanMemberUseCase;
import com.minewaku.chatter.message.guild.api.command.JoinByInviteUseCase;
import com.minewaku.chatter.message.guild.api.command.KickMemberUseCase;
import com.minewaku.chatter.message.guild.api.command.LeaveGuildUseCase;
import com.minewaku.chatter.message.guild.api.command.TransferOwnershipUseCase;
import com.minewaku.chatter.message.guild.api.command.UnbanMemberUseCase;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException.Reason;
import com.minewaku.chatter.message.guild.api.exception.NotAMemberException;
import com.minewaku.chatter.message.guild.api.exception.OwnerCannotLeaveException;
import com.minewaku.chatter.message.guild.api.exception.OwnerProtectedException;
import com.minewaku.chatter.message.guild.api.query.ListBansUseCase;
import com.minewaku.chatter.message.guild.internal.application.command.BanMemberService;
import com.minewaku.chatter.message.guild.internal.application.command.JoinByInviteService;
import com.minewaku.chatter.message.guild.internal.application.command.KickMemberService;
import com.minewaku.chatter.message.guild.internal.application.command.LeaveGuildService;
import com.minewaku.chatter.message.guild.internal.application.command.TransferOwnershipService;
import com.minewaku.chatter.message.guild.internal.application.command.UnbanMemberService;
import com.minewaku.chatter.message.guild.internal.application.query.ListBansService;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.MemberRemoved;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.OwnershipTransferred;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.RemovalReason;
import com.minewaku.chatter.message.guild.internal.model.Invite;
import com.minewaku.chatter.message.guild.internal.model.InviteCode;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class MembershipServicesTest {

    private final FakeGuildStore store = GuildFixture.store();
    private final GuildAccess access = new GuildAccess(store, store);
    private final LeaveGuildService leave = new LeaveGuildService(access, store, store, CLOCK);
    private final KickMemberService kick = new KickMemberService(access, store, store, CLOCK);
    private final BanMemberService ban = new BanMemberService(access, store, store, store, CLOCK);
    private final UnbanMemberService unban = new UnbanMemberService(access, store);
    private final TransferOwnershipService transfer = new TransferOwnershipService(access, store, store, store, CLOCK);
    private final JoinByInviteService join = new JoinByInviteService(store, store, store, store, store, store, CLOCK);

    @Test
    void aMemberLeaves() {
        leave.handle(new LeaveGuildUseCase.Command(MEMBER.value(), GUILD.value()));

        assertThat(store.exists(GUILD, MEMBER)).isFalse();
        assertThat(store.locked).containsExactly(GUILD);
        assertRemoved(RemovalReason.LEFT);
    }

    @Test
    void theOwnerCannotLeaveAndAStrangerHasNothingToLeave() {
        assertThatThrownBy(() -> leave.handle(new LeaveGuildUseCase.Command(OWNER.value(), GUILD.value())))
                .isInstanceOf(OwnerCannotLeaveException.class);
        assertDenied(() -> leave.handle(new LeaveGuildUseCase.Command(STRANGER.value(), GUILD.value())),
                Reason.NOT_A_MEMBER);
        assertThat(store.exists(GUILD, OWNER)).isTrue();
        assertThat(store.events).isEmpty();
    }

    @Test
    void theOwnerKicksAMember() {
        var result = kick.handle(new KickMemberUseCase.Command(OWNER.value(), GUILD.value(), MEMBER.value()));

        assertThat(result.removed()).isTrue();
        assertThat(store.exists(GUILD, MEMBER)).isFalse();
        assertRemoved(RemovalReason.KICKED);
    }

    @Test
    void kickingSomeoneWhoIsNotAMemberChangesNothing() {
        var result = kick.handle(new KickMemberUseCase.Command(OWNER.value(), GUILD.value(), STRANGER.value()));

        assertThat(result.removed()).isFalse();
        assertThat(store.events).isEmpty();
    }

    @Test
    void nobodyKicksOrBansTheOwnerAndMembersKickNobody() {
        assertThatThrownBy(() -> kick.handle(new KickMemberUseCase.Command(OWNER.value(), GUILD.value(), OWNER.value())))
                .isInstanceOf(OwnerProtectedException.class);
        assertThatThrownBy(() ->
                        ban.handle(new BanMemberUseCase.Command(OWNER.value(), GUILD.value(), OWNER.value(), null)))
                .isInstanceOf(OwnerProtectedException.class);
        assertDenied(() -> kick.handle(new KickMemberUseCase.Command(MEMBER.value(), GUILD.value(), OWNER.value())),
                Reason.NOT_THE_OWNER);
        assertDenied(() -> ban.handle(new BanMemberUseCase.Command(MEMBER.value(), GUILD.value(), STRANGER.value(), null)),
                Reason.NOT_THE_OWNER);
        assertThat(store.bans).isEmpty();
        assertThat(store.members).hasSize(2);
    }

    @Test
    void aBanRemovesTheMembershipAndKeepsTheUserOut() {
        var result = ban.handle(new BanMemberUseCase.Command(OWNER.value(), GUILD.value(), MEMBER.value(), " spam "));

        assertThat(result.removed()).isTrue();
        assertThat(store.exists(GUILD, MEMBER)).isFalse();
        assertThat(store.bans).singleElement().satisfies(saved -> {
            assertThat(saved.reason().value()).isEqualTo("spam");
            assertThat(saved.bannedBy()).isEqualTo(OWNER);
            assertThat(saved.bannedAt()).isEqualTo(NOW);
        });
        assertRemoved(RemovalReason.BANNED);

        store.insert(new Invite(InviteCode.of("ABCDEFGH"), GUILD, OWNER, null, 0, null, NOW));
        assertDenied(() -> join.handle(new JoinByInviteUseCase.Command(MEMBER.value(), "ABCDEFGH")), Reason.BANNED);
        assertThat(store.invites.get(InviteCode.of("ABCDEFGH")).uses()).isZero();
    }

    @Test
    void aUserWhoNeverJoinedCanBeBannedWithoutAnnouncement() {
        var result = ban.handle(new BanMemberUseCase.Command(OWNER.value(), GUILD.value(), STRANGER.value(), null));

        assertThat(result.removed()).isFalse();
        assertThat(store.isBanned(GUILD, STRANGER)).isTrue();
        assertThat(store.bans.get(0).reason()).isNull();
        assertThat(store.events).isEmpty();
    }

    @Test
    void aTooLongReasonIsRefused() {
        assertThatThrownBy(() -> ban.handle(
                        new BanMemberUseCase.Command(OWNER.value(), GUILD.value(), MEMBER.value(), "x".repeat(513))))
                .isInstanceOf(InvalidValueException.class);
        assertThat(store.exists(GUILD, MEMBER)).isTrue();
    }

    @Test
    void anUnbannedUserMayJoinAgain() {
        ban.handle(new BanMemberUseCase.Command(OWNER.value(), GUILD.value(), MEMBER.value(), null));

        assertThat(unban.handle(new UnbanMemberUseCase.Command(OWNER.value(), GUILD.value(), MEMBER.value())).unbanned())
                .isTrue();
        assertThat(unban.handle(new UnbanMemberUseCase.Command(OWNER.value(), GUILD.value(), MEMBER.value())).unbanned())
                .isFalse();
        store.insert(new Invite(InviteCode.of("ABCDEFGH"), GUILD, OWNER, null, 0, null, NOW));
        assertThat(join.handle(new JoinByInviteUseCase.Command(MEMBER.value(), "ABCDEFGH")).joined()).isTrue();
    }

    @Test
    void onlyTheOwnerSeesTheBans() {
        ban.handle(new BanMemberUseCase.Command(OWNER.value(), GUILD.value(), STRANGER.value(), "why"));
        var list = new ListBansService(access, store);

        assertThat(list.handle(new ListBansUseCase.Query(OWNER.value(), GUILD.value())).bans())
                .singleElement()
                .satisfies(view -> {
                    assertThat(view.userId()).isEqualTo(STRANGER.value());
                    assertThat(view.reason()).isEqualTo("why");
                });
        assertDenied(() -> list.handle(new ListBansUseCase.Query(MEMBER.value(), GUILD.value())), Reason.NOT_THE_OWNER);
    }

    @Test
    void ownershipGoesToAMemberAndTheOldOwnerMayThenLeave() {
        transfer.handle(new TransferOwnershipUseCase.Command(OWNER.value(), GUILD.value(), MEMBER.value()));

        assertThat(store.guilds.get(GUILD).ownerId()).isEqualTo(MEMBER);
        assertThat(store.events).singleElement().isInstanceOfSatisfying(OwnershipTransferred.class, event -> {
            assertThat(event.previousOwnerId()).isEqualTo(OWNER);
            assertThat(event.newOwnerId()).isEqualTo(MEMBER);
            assertThat(event.guild()).isEqualTo(store.guilds.get(GUILD));
        });

        leave.handle(new LeaveGuildUseCase.Command(OWNER.value(), GUILD.value()));
        assertThat(store.exists(GUILD, OWNER)).isFalse();
    }

    @Test
    void ownershipCannotGoToANonMemberNorBeGivenByAMember() {
        assertThatThrownBy(() -> transfer.handle(
                        new TransferOwnershipUseCase.Command(OWNER.value(), GUILD.value(), STRANGER.value())))
                .isInstanceOf(NotAMemberException.class);
        assertDenied(() -> transfer.handle(
                        new TransferOwnershipUseCase.Command(MEMBER.value(), GUILD.value(), MEMBER.value())),
                Reason.NOT_THE_OWNER);
        assertThat(store.guilds.get(GUILD).ownerId()).isEqualTo(OWNER);
        assertThat(store.events).isEmpty();
    }

    @Test
    void handingTheGuildToItsOwnerChangesNothing() {
        transfer.handle(new TransferOwnershipUseCase.Command(OWNER.value(), GUILD.value(), OWNER.value()));

        assertThat(store.events).isEmpty();
    }

    private void assertRemoved(RemovalReason reason) {
        assertThat(store.events).singleElement().isInstanceOfSatisfying(MemberRemoved.class, event -> {
            assertThat(event.guildId()).isEqualTo(GUILD);
            assertThat(event.reason()).isEqualTo(reason);
        });
    }

    private static void assertDenied(ThrowingCallable call, Reason reason) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(GuildAccessDeniedException.class, e -> assertThat(e.reason()).isEqualTo(reason));
    }
}
