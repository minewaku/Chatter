package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minewaku.chatter.message.guild.internal.model.Ban;
import com.minewaku.chatter.message.guild.internal.model.BanReason;
import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.ChannelName;
import com.minewaku.chatter.message.guild.internal.model.ChannelTopic;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildDescription;
import com.minewaku.chatter.message.guild.internal.model.GuildName;
import com.minewaku.chatter.message.guild.internal.model.Member;
import com.minewaku.chatter.message.guild.internal.port.BanRepository;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.guild.internal.port.MemberRepository;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess.Role;
import com.minewaku.chatter.message.message.internal.port.ChannelAccessCache;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.support.TransactionTemplate;

/** Bans, the access check of the message context and its cache, and the guild lock every membership change takes. */
@SpringJUnitConfig(GuildJdbcTestSupport.Config.class)
class MembershipJdbcTest extends GuildJdbcTestSupport {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final GuildId GUILD = GuildId.of(1);
    private static final ChannelId CHANNEL = ChannelId.of(10);
    private static final UserId OWNER = UserId.of(7);
    private static final UserId MEMBER = UserId.of(8);
    private static final UserId STRANGER = UserId.of(9);

    @Autowired
    private GuildRepository guilds;

    @Autowired
    private ChannelRepository channels;

    @Autowired
    private MemberRepository members;

    @Autowired
    private BanRepository bans;

    @Autowired
    private ChannelMembership membership;

    @Autowired
    private ChannelAccessCache cache;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TransactionTemplate transaction;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM guild").update();
        guilds.insert(new Guild(GUILD, OWNER, GuildName.of("Guild"), GuildDescription.of(""), null, T0));
        channels.insert(new Channel(CHANNEL, GUILD, ChannelName.of("general"), ChannelTopic.of(""), T0));
        members.insert(new Member(GUILD, OWNER, T0));
        members.insert(new Member(GUILD, MEMBER, T0));
    }

    @AfterEach
    void suspendCache() {
        cache.suspend();
    }

    @Test
    void accessNamesTheGuildAndTheRole() {
        assertThat(membership.accessOf(OWNER, CHANNEL)).isEqualTo(new ChannelAccess(GUILD, Role.OWNER));
        assertThat(membership.accessOf(MEMBER, CHANNEL)).isEqualTo(new ChannelAccess(GUILD, Role.MEMBER));
        assertThat(membership.accessOf(STRANGER, CHANNEL)).isEqualTo(ChannelAccess.NONE);
        assertThat(membership.accessOf(OWNER, ChannelId.of(999))).isEqualTo(ChannelAccess.NONE);
        assertThat(membership.canPost(MEMBER, CHANNEL)).isTrue();
    }

    @Test
    void accessFollowsOwnershipAndMembership() {
        guilds.update(guilds.find(GUILD).orElseThrow().withOwner(MEMBER));
        members.delete(GUILD, OWNER);

        assertThat(membership.accessOf(MEMBER, CHANNEL).role()).isEqualTo(Role.OWNER);
        assertThat(membership.accessOf(OWNER, CHANNEL)).isEqualTo(ChannelAccess.NONE);
    }

    @Test
    void aSuspendedCacheRemembersNothing() {
        assertThat(membership.canPost(MEMBER, CHANNEL)).isTrue();
        members.delete(GUILD, MEMBER);

        assertThat(membership.canPost(MEMBER, CHANNEL)).isFalse();
    }

    @Test
    void aResumedCacheRemembersAccessUntilTheChangeIsAnnounced() {
        cache.resume();
        assertThat(membership.canPost(MEMBER, CHANNEL)).isTrue();
        members.delete(GUILD, MEMBER);

        assertThat(membership.canPost(MEMBER, CHANNEL)).isTrue(); // the announcement has not arrived yet
        cache.forgetMember(GuildId.of(2), MEMBER);
        assertThat(membership.canPost(MEMBER, CHANNEL)).isTrue(); // another guild
        cache.forgetMember(GUILD, MEMBER);
        assertThat(membership.canPost(MEMBER, CHANNEL)).isFalse();
    }

    @Test
    void noAccessIsNeverRemembered() {
        cache.resume();
        assertThat(membership.canPost(STRANGER, CHANNEL)).isFalse();
        members.insert(new Member(GUILD, STRANGER, T0));

        assertThat(membership.canPost(STRANGER, CHANNEL)).isTrue();
    }

    @Test
    void aDeletedChannelOrGuildIsForgotten() {
        cache.resume();
        assertThat(membership.canPost(MEMBER, CHANNEL)).isTrue();
        assertThat(membership.canPost(OWNER, CHANNEL)).isTrue();
        members.delete(GUILD, MEMBER);
        members.delete(GUILD, OWNER);

        cache.forgetChannel(ChannelId.of(11));
        assertThat(membership.canPost(MEMBER, CHANNEL)).isTrue();
        cache.forgetChannel(CHANNEL);
        assertThat(membership.canPost(MEMBER, CHANNEL)).isFalse();

        assertThat(membership.canPost(OWNER, CHANNEL)).isFalse(); // forgotten with the channel too
        members.insert(new Member(GUILD, OWNER, T0));
        assertThat(membership.canPost(OWNER, CHANNEL)).isTrue();
        members.delete(GUILD, OWNER);
        cache.forgetGuild(GUILD);
        assertThat(membership.canPost(OWNER, CHANNEL)).isFalse();
    }

    @Test
    void anOwnershipChangeIsForgottenPerMember() {
        cache.resume();
        assertThat(membership.accessOf(MEMBER, CHANNEL).role()).isEqualTo(Role.MEMBER);
        guilds.update(guilds.find(GUILD).orElseThrow().withOwner(MEMBER));

        cache.forgetMember(GUILD, MEMBER);
        assertThat(membership.accessOf(MEMBER, CHANNEL).role()).isEqualTo(Role.OWNER);
    }

    @Test
    void aBanIsReplacedListedAndLifted() {
        bans.save(new Ban(GUILD, STRANGER, OWNER, null, T0));
        bans.save(new Ban(GUILD, STRANGER, OWNER, BanReason.ofNullable("spam"), T0.plusSeconds(5)));
        bans.save(new Ban(GUILD, MEMBER, OWNER, null, T0.plusSeconds(1)));

        assertThat(bans.isBanned(GUILD, STRANGER)).isTrue();
        assertThat(bans.listBans(GUILD)).extracting(Ban::userId).containsExactly(STRANGER, MEMBER);
        assertThat(bans.listBans(GUILD).get(0).reason()).isEqualTo(new BanReason("spam"));

        assertThat(bans.deleteBan(GUILD, STRANGER)).isTrue();
        assertThat(bans.deleteBan(GUILD, STRANGER)).isFalse();
        assertThat(bans.isBanned(GUILD, STRANGER)).isFalse();

        guilds.delete(GUILD);
        assertThat(bans.isBanned(GUILD, MEMBER)).isFalse();
    }

    @Test
    void aSecondWriterWaitsForTheGuildLock() throws Exception {
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Void> holder = CompletableFuture.runAsync(() -> transaction.executeWithoutResult(status -> {
            guilds.lock(GUILD);
            locked.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
        try {
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                        jdbc.sql("SET LOCAL lock_timeout = '300ms'").update();
                        guilds.lock(GUILD);
                    }))
                    .isInstanceOf(DataAccessException.class);
        } finally {
            release.countDown();
            holder.get(10, TimeUnit.SECONDS);
        }
        Boolean free = transaction.execute(status -> guilds.lock(GUILD).isPresent());
        assertThat(free).isTrue();
    }
}
