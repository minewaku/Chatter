package com.minewaku.chatter.message.guild.internal.application;

import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.CLOCK;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.GUILD;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.MEMBER;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.NOW;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.OWNER;
import static com.minewaku.chatter.message.guild.internal.application.GuildFixture.STRANGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minewaku.chatter.message.guild.api.command.CreateInviteUseCase;
import com.minewaku.chatter.message.guild.api.command.JoinByInviteUseCase;
import com.minewaku.chatter.message.guild.api.command.RevokeInviteUseCase;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException.Reason;
import com.minewaku.chatter.message.guild.api.exception.InviteNotFoundException;
import com.minewaku.chatter.message.guild.api.exception.InviteUnusableException;
import com.minewaku.chatter.message.guild.api.query.ListInvitesUseCase;
import com.minewaku.chatter.message.guild.api.query.ListMembersUseCase;
import com.minewaku.chatter.message.guild.api.view.InviteView;
import com.minewaku.chatter.message.guild.api.view.MemberView;
import com.minewaku.chatter.message.guild.internal.application.command.CreateInviteService;
import com.minewaku.chatter.message.guild.internal.application.command.JoinByInviteService;
import com.minewaku.chatter.message.guild.internal.application.command.RevokeInviteService;
import com.minewaku.chatter.message.guild.internal.application.query.ListInvitesService;
import com.minewaku.chatter.message.guild.internal.application.query.ListMembersService;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.MemberAdded;
import com.minewaku.chatter.message.guild.internal.model.Invite;
import com.minewaku.chatter.message.guild.internal.model.InviteCode;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.Test;

class InviteAndMemberServicesTest {

    private static final InviteCode CODE = InviteCode.of("ABCDEFGH");

    private final FakeGuildStore store = GuildFixture.store();
    private final GuildAccess access = new GuildAccess(store, store);
    private final Deque<InviteCode> codes = new ArrayDeque<>(List.of(CODE));
    private final CreateInviteService create = new CreateInviteService(access, store, codes::pop, CLOCK);
    private final JoinByInviteService join = new JoinByInviteService(store, store, store, store, store, store, CLOCK);
    private final RevokeInviteService revoke = new RevokeInviteService(access, store);

    @Test
    void theOwnerCreatesAnInviteWithLimits() {
        InviteView invite = create.handle(new CreateInviteUseCase.Command(OWNER.value(), GUILD.value(), 5, 3600L))
                .invite();

        assertThat(invite.code()).isEqualTo("ABCDEFGH");
        assertThat(invite.maxUses()).isEqualTo(5);
        assertThat(invite.uses()).isZero();
        assertThat(invite.expiresAt()).isEqualTo(NOW.plusSeconds(3600));
        assertThat(invite.inviterId()).isEqualTo(OWNER.value());
        assertThat(store.locked).containsExactly(GUILD);
    }

    @Test
    void anInviteMayHaveNoLimitAtAll() {
        InviteView invite = create.handle(new CreateInviteUseCase.Command(OWNER.value(), GUILD.value(), null, null))
                .invite();

        assertThat(invite.maxUses()).isNull();
        assertThat(invite.expiresAt()).isNull();
    }

    @Test
    void limitsOutsideTheirRangeAreRefused() {
        for (Integer maxUses : new Integer[] {0, 1001}) {
            assertThatThrownBy(() -> create.handle(
                            new CreateInviteUseCase.Command(OWNER.value(), GUILD.value(), maxUses, null)))
                    .isInstanceOf(InvalidValueException.class);
        }
        for (Long expires : new Long[] {59L, 30L * 24 * 3600 + 1}) {
            assertThatThrownBy(() -> create.handle(
                            new CreateInviteUseCase.Command(OWNER.value(), GUILD.value(), null, expires)))
                    .isInstanceOf(InvalidValueException.class);
        }
        assertThat(store.invites).isEmpty();
    }

    @Test
    void aMemberCannotCreateOrListInvites() {
        assertThatThrownBy(() -> create.handle(new CreateInviteUseCase.Command(MEMBER.value(), GUILD.value(), null, null)))
                .isInstanceOfSatisfying(GuildAccessDeniedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.NOT_THE_OWNER));
        assertThatThrownBy(() -> new ListInvitesService(access, store)
                        .handle(new ListInvitesUseCase.Query(MEMBER.value(), GUILD.value())))
                .isInstanceOf(GuildAccessDeniedException.class);
    }

    @Test
    void aTakenCodeIsDrawnAgain() {
        store.insert(invite(0, null, null));
        codes.clear();
        codes.addAll(List.of(CODE, InviteCode.of("JKMNPQRS")));

        InviteView invite = create.handle(new CreateInviteUseCase.Command(OWNER.value(), GUILD.value(), null, null))
                .invite();

        assertThat(invite.code()).isEqualTo("JKMNPQRS");
    }

    @Test
    void joiningAddsTheMemberCountsOneUseAndIsAnnounced() {
        store.insert(invite(0, 2, null));

        var result = join.handle(new JoinByInviteUseCase.Command(STRANGER.value(), CODE.value()));

        assertThat(result.joined()).isTrue();
        assertThat(result.guild().id()).isEqualTo(GUILD.value());
        assertThat(result.guild().channels()).hasSize(1);
        assertThat(store.exists(GUILD, STRANGER)).isTrue();
        assertThat(store.invites.get(CODE).uses()).isEqualTo(1);
        assertThat(store.locked).containsExactly(GUILD);
        assertThat(store.events).singleElement().isInstanceOfSatisfying(MemberAdded.class, event -> {
            assertThat(event.member().userId()).isEqualTo(STRANGER);
            assertThat(event.member().joinedAt()).isEqualTo(NOW);
        });
    }

    @Test
    void joiningAgainChangesNothing() {
        store.insert(invite(0, 1, null));

        var result = join.handle(new JoinByInviteUseCase.Command(MEMBER.value(), "  abcdefgh "));

        assertThat(result.joined()).isFalse();
        assertThat(store.invites.get(CODE).uses()).isZero();
        assertThat(store.events).isEmpty();
    }

    @Test
    void anUnknownCodeIsNotFound() {
        assertThatThrownBy(() -> join.handle(new JoinByInviteUseCase.Command(STRANGER.value(), CODE.value())))
                .isInstanceOf(InviteNotFoundException.class);
    }

    @Test
    void anExpiredOrUsedUpInviteLetsNobodyIn() {
        store.insert(invite(0, null, NOW.minusSeconds(1)));
        assertThatThrownBy(() -> join.handle(new JoinByInviteUseCase.Command(STRANGER.value(), CODE.value())))
                .isInstanceOfSatisfying(InviteUnusableException.class,
                        e -> assertThat(e.reason()).isEqualTo(InviteUnusableException.Reason.EXPIRED));

        store.invites.clear();
        store.insert(invite(3, 3, null));
        assertThatThrownBy(() -> join.handle(new JoinByInviteUseCase.Command(STRANGER.value(), CODE.value())))
                .isInstanceOfSatisfying(InviteUnusableException.class,
                        e -> assertThat(e.reason()).isEqualTo(InviteUnusableException.Reason.USED_UP));

        assertThat(store.exists(GUILD, STRANGER)).isFalse();
        assertThat(store.events).isEmpty();
    }

    @Test
    void onlyTheOwnerRevokesAnInvite() {
        store.insert(invite(0, null, null));

        assertThatThrownBy(() -> revoke.handle(new RevokeInviteUseCase.Command(MEMBER.value(), CODE.value())))
                .isInstanceOf(GuildAccessDeniedException.class);
        assertThat(store.invites).containsKey(CODE);

        revoke.handle(new RevokeInviteUseCase.Command(OWNER.value(), CODE.value()));
        assertThat(store.invites).isEmpty();

        assertThatThrownBy(() -> revoke.handle(new RevokeInviteUseCase.Command(OWNER.value(), CODE.value())))
                .isInstanceOf(InviteNotFoundException.class);
    }

    @Test
    void theOwnerListsTheInvites() {
        store.insert(invite(1, 5, null));

        assertThat(new ListInvitesService(access, store)
                        .handle(new ListInvitesUseCase.Query(OWNER.value(), GUILD.value()))
                        .invites())
                .singleElement()
                .satisfies(invite -> assertThat(invite.uses()).isEqualTo(1));
    }

    @Test
    void membersArePagedAndTheOwnerIsMarked() {
        var list = new ListMembersService(access, store);

        List<MemberView> first = list.handle(new ListMembersUseCase.Query(MEMBER.value(), GUILD.value(), null, 1))
                .members();
        List<MemberView> rest = list.handle(
                        new ListMembersUseCase.Query(MEMBER.value(), GUILD.value(), first.get(0).userId(), null))
                .members();

        assertThat(first).singleElement().satisfies(member -> {
            assertThat(member.userId()).isEqualTo(OWNER.value());
            assertThat(member.owner()).isTrue();
        });
        assertThat(rest).singleElement().satisfies(member -> {
            assertThat(member.userId()).isEqualTo(MEMBER.value());
            assertThat(member.owner()).isFalse();
        });
    }

    @Test
    void strangersCannotListMembersAndTheLimitIsBounded() {
        var list = new ListMembersService(access, store);

        assertThatThrownBy(() -> list.handle(new ListMembersUseCase.Query(STRANGER.value(), GUILD.value(), null, null)))
                .isInstanceOf(GuildAccessDeniedException.class);
        assertThatThrownBy(() -> list.handle(new ListMembersUseCase.Query(MEMBER.value(), GUILD.value(), null, 0)))
                .isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> list.handle(new ListMembersUseCase.Query(MEMBER.value(), GUILD.value(), null, 1001)))
                .isInstanceOf(InvalidValueException.class);
    }

    private static Invite invite(int uses, Integer maxUses, Instant expiresAt) {
        Instant created = NOW.minus(Duration.ofHours(1));
        return new Invite(CODE, GUILD, OWNER, maxUses, uses, expiresAt, created);
    }
}
