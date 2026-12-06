package com.minewaku.chatter.message.message.internal.fixture;

import com.minewaku.chatter.message.guild.internal.model.GuildName;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Fixture for the negative architecture test: a class of the message context that reaches into a persistence framework
 * and into the guild context's internals.
 */
public class ViolatingCoreModel {

    private JdbcClient jdbc;
    private GuildName guildName;

    public JdbcClient jdbc() {
        return jdbc;
    }

    public GuildName guildName() {
        return guildName;
    }
}
