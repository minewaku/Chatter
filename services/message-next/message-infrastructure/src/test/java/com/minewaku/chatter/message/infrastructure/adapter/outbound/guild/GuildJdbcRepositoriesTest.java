package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.ChannelName;
import com.minewaku.chatter.message.guild.internal.model.ChannelTopic;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildDescription;
import com.minewaku.chatter.message.guild.internal.model.GuildName;
import com.minewaku.chatter.message.guild.internal.model.Member;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.guild.internal.port.MemberRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.ImageId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

@SpringJUnitConfig(GuildJdbcTestSupport.Config.class)
class GuildJdbcRepositoriesTest extends GuildJdbcTestSupport {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final UserId OWNER = UserId.of(7);
    private static final UserId OTHER = UserId.of(8);

    @Autowired
    private GuildRepository guilds;

    @Autowired
    private ChannelRepository channels;

    @Autowired
    private MemberRepository members;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TransactionTemplate transaction;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM guild").update();
    }

    @Test
    void aGuildIsReadBackAsWrittenAndUpdatedInPlace() {
        Guild guild = guild(1);
        guilds.insert(guild);
        assertThat(guilds.find(guild.id())).contains(guild);

        Guild updated = guild.withDetails(GuildName.of("Renamed"), GuildDescription.of("about"))
                .withIcon(new ImageId(UUID.randomUUID()))
                .withOwner(OTHER);
        guilds.update(updated);

        assertThat(guilds.find(guild.id())).contains(updated);
    }

    @Test
    void lockingAGuildNeedsATransaction() {
        guilds.insert(guild(1));

        assertThatThrownBy(() -> guilds.lock(GuildId.of(1))).isInstanceOf(IllegalTransactionStateException.class);
        Optional<Guild> existing = transaction.execute(status -> guilds.lock(GuildId.of(1)));
        Optional<Guild> missing = transaction.execute(status -> guilds.lock(GuildId.of(2)));
        assertThat(existing).isPresent();
        assertThat(missing).isEmpty();
    }

    @Test
    void deletingAGuildTakesItsChannelsAndMembersWithIt() {
        Guild guild = guild(1);
        guilds.insert(guild);
        channels.insert(channel(10, guild.id()));
        members.insert(new Member(guild.id(), OWNER, T0));

        guilds.delete(guild.id());

        assertThat(channels.find(ChannelId.of(10))).isEmpty();
        assertThat(members.exists(guild.id(), OWNER)).isFalse();
    }

    @Test
    void myGuildsAreTheOnesIAmAMemberOf() {
        guilds.insert(guild(1));
        guilds.insert(guild(2));
        guilds.insert(guild(3));
        members.insert(new Member(GuildId.of(2), OTHER, T0));
        members.insert(new Member(GuildId.of(1), OTHER, T0));

        assertThat(guilds.listForMember(OTHER)).extracting(Guild::id).containsExactly(GuildId.of(1), GuildId.of(2));
        assertThat(guilds.listForMember(UserId.of(99))).isEmpty();
    }

    @Test
    void channelsAreListedOldestFirstPerGuild() {
        guilds.insert(guild(1));
        guilds.insert(guild(2));
        channels.insert(channel(12, GuildId.of(1)));
        channels.insert(channel(11, GuildId.of(1)));
        channels.insert(channel(20, GuildId.of(2)));

        assertThat(channels.listByGuild(GuildId.of(1))).extracting(Channel::id)
                .containsExactly(ChannelId.of(11), ChannelId.of(12));
        assertThat(channels.listByGuilds(List.of(GuildId.of(2), GuildId.of(1)))).extracting(Channel::id)
                .containsExactly(ChannelId.of(11), ChannelId.of(12), ChannelId.of(20));
        assertThat(channels.listByGuilds(List.of())).isEmpty();
    }

    @Test
    void aChannelIsUpdatedAndDeleted() {
        guilds.insert(guild(1));
        Channel channel = channel(10, GuildId.of(1));
        channels.insert(channel);

        Channel updated = channel.withDetails(ChannelName.of("random"), ChannelTopic.of("anything"));
        channels.update(updated);
        assertThat(channels.find(channel.id())).contains(updated);

        channels.delete(channel.id());
        assertThat(channels.find(channel.id())).isEmpty();
    }

    @Test
    void joiningTwiceKeepsTheFirstMembership() {
        guilds.insert(guild(1));
        Member first = new Member(GuildId.of(1), OTHER, T0);

        assertThat(members.insert(first)).isTrue();
        assertThat(members.insert(new Member(GuildId.of(1), OTHER, T0.plusSeconds(60)))).isFalse();
        assertThat(members.find(GuildId.of(1), OTHER)).contains(first);

        assertThat(members.delete(GuildId.of(1), OTHER)).isTrue();
        assertThat(members.delete(GuildId.of(1), OTHER)).isFalse();
    }

    @Test
    void membersArePagedByUserId() {
        guilds.insert(guild(1));
        for (long user : new long[] {30, 10, 20, 40}) {
            members.insert(new Member(GuildId.of(1), UserId.of(user), T0));
        }

        assertThat(members.page(GuildId.of(1), null, 2)).extracting(Member::userId)
                .containsExactly(UserId.of(10), UserId.of(20));
        assertThat(members.page(GuildId.of(1), UserId.of(20), 2)).extracting(Member::userId)
                .containsExactly(UserId.of(30), UserId.of(40));
    }

    private static Guild guild(long id) {
        return new Guild(GuildId.of(id), OWNER, GuildName.of("Guild " + id), GuildDescription.of(""), null, T0);
    }

    private static Channel channel(long id, GuildId guildId) {
        return new Channel(ChannelId.of(id), guildId, ChannelName.of("general"), ChannelTopic.of(""), T0);
    }
}
