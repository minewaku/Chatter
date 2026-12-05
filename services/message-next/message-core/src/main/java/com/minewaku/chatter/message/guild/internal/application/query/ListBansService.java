package com.minewaku.chatter.message.guild.internal.application.query;

import com.minewaku.chatter.message.guild.api.query.ListBansUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.application.GuildViews;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.port.BanRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import org.springframework.stereotype.Service;

@Service
public class ListBansService implements ListBansUseCase {

    private final GuildAccess access;
    private final BanRepository bans;

    public ListBansService(GuildAccess access, BanRepository bans) {
        this.access = access;
        this.bans = bans;
    }

    @Override
    public Result handle(Query query) {
        Guild guild = access.read(GuildId.of(query.guildId()), UserId.of(query.userId()), Action.MANAGE_MEMBERS);
        return new Result(bans.listBans(guild.id()).stream().map(GuildViews::of).toList());
    }
}
