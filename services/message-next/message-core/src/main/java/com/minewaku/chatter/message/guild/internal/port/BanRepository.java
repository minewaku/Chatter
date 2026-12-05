package com.minewaku.chatter.message.guild.internal.port;

import com.minewaku.chatter.message.guild.internal.model.Ban;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.util.List;

public interface BanRepository {

    /** Bans the user; banning again replaces who, why and when. */
    void save(Ban ban);

    boolean isBanned(GuildId guildId, UserId userId);

    /** False when the user was not banned. */
    boolean deleteBan(GuildId guildId, UserId userId);

    /** Newest first. */
    List<Ban> listBans(GuildId guildId);
}
