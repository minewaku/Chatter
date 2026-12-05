package com.minewaku.chatter.message.guild.internal.application;

import com.minewaku.chatter.message.guild.internal.model.Channel;
import com.minewaku.chatter.message.guild.internal.model.ChannelName;
import com.minewaku.chatter.message.guild.internal.model.ChannelTopic;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildDescription;
import com.minewaku.chatter.message.guild.internal.model.GuildName;
import com.minewaku.chatter.message.guild.internal.model.Member;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

/** A guild owned by {@link #OWNER} with {@link #MEMBER} as a member and one channel; {@link #STRANGER} is outside. */
public final class GuildFixture {

    public static final Instant CREATED = Instant.parse("2026-12-01T10:00:00Z");
    public static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    public static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    public static final UserId OWNER = UserId.of(1);
    public static final UserId MEMBER = UserId.of(2);
    public static final UserId STRANGER = UserId.of(3);
    public static final GuildId GUILD = GuildId.of(100);
    public static final ChannelId CHANNEL = ChannelId.of(200);

    private GuildFixture() {}

    public static FakeGuildStore store() {
        FakeGuildStore store = new FakeGuildStore();
        store.insert(new Guild(GUILD, OWNER, GuildName.of("Guild"), GuildDescription.of("about"), null, CREATED));
        store.insert(new Member(GUILD, OWNER, CREATED));
        store.insert(new Member(GUILD, MEMBER, CREATED));
        store.insert(new Channel(CHANNEL, GUILD, ChannelName.of("general"), ChannelTopic.of(""), CREATED));
        return store;
    }
}
