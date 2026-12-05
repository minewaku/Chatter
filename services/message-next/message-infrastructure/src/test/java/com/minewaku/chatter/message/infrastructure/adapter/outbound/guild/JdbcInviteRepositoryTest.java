package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild;

import static org.assertj.core.api.Assertions.assertThat;

import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildDescription;
import com.minewaku.chatter.message.guild.internal.model.GuildName;
import com.minewaku.chatter.message.guild.internal.model.Invite;
import com.minewaku.chatter.message.guild.internal.model.InviteCode;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.guild.internal.port.InviteRepository;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.invite.random.SecureRandomInviteCodes;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(GuildJdbcTestSupport.Config.class)
class JdbcInviteRepositoryTest extends GuildJdbcTestSupport {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final GuildId GUILD = GuildId.of(1);
    private static final InviteCode CODE = InviteCode.of("ABCDEFGH");

    @Autowired
    private GuildRepository guilds;

    @Autowired
    private InviteRepository invites;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM guild").update();
        guilds.insert(new Guild(GUILD, UserId.of(7), GuildName.of("Guild"), GuildDescription.of(""), null, T0));
    }

    @Test
    void anInviteIsReadBackAsWrittenAndATakenCodeIsRefused() {
        Invite invite = invite(CODE, 5, T0.plusSeconds(3600));

        assertThat(invites.insert(invite)).isTrue();
        assertThat(invites.insert(invite(CODE, null, null))).isFalse();
        assertThat(invites.find(CODE)).contains(invite);
    }

    @Test
    void usesAreCountedUntilTheLimit() {
        invites.insert(invite(CODE, 2, null));

        assertThat(invites.use(CODE, T0)).isTrue();
        assertThat(invites.use(CODE, T0)).isTrue();
        assertThat(invites.use(CODE, T0)).isFalse();
        assertThat(invites.find(CODE).orElseThrow().uses()).isEqualTo(2);
    }

    @Test
    void anExpiredInviteIsNotUsed() {
        invites.insert(invite(CODE, null, T0.plusSeconds(60)));

        assertThat(invites.use(CODE, T0.plusSeconds(59))).isTrue();
        assertThat(invites.use(CODE, T0.plusSeconds(60))).isFalse();
        assertThat(invites.use(InviteCode.of("ZZZZZZZZ"), T0)).isFalse();
    }

    @Test
    void theLastUseGoesToExactlyOneOfManyCallers() throws Exception {
        invites.insert(invite(CODE, 1, null));
        int callers = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(callers);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < callers; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return invites.use(CODE, T0);
                }));
            }
            start.countDown();
            int granted = 0;
            for (Future<Boolean> result : results) {
                granted += result.get() ? 1 : 0;
            }
            assertThat(granted).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void invitesAreListedNewestFirstAndGoWithTheirGuild() {
        invites.insert(invite(CODE, null, null));
        Invite newer = new Invite(InviteCode.of("JKMNPQRS"), GUILD, UserId.of(7), null, 0, null, T0.plusSeconds(1));
        invites.insert(newer);

        assertThat(invites.listInvites(GUILD)).extracting(Invite::code)
                .containsExactly(newer.code(), CODE);

        assertThat(invites.delete(CODE)).isTrue();
        assertThat(invites.delete(CODE)).isFalse();
        guilds.delete(GUILD);
        assertThat(invites.find(newer.code())).isEmpty();
    }

    @Test
    void generatedCodesAreValid() {
        SecureRandomInviteCodes codes = new SecureRandomInviteCodes();
        for (int i = 0; i < 100; i++) {
            assertThat(codes.next().value()).hasSize(InviteCode.LENGTH);
        }
    }

    private static Invite invite(InviteCode code, Integer maxUses, Instant expiresAt) {
        return new Invite(code, GUILD, UserId.of(7), maxUses, 0, expiresAt, T0);
    }
}
