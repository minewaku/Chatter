package com.minewaku.chatter.message.guild.internal.application.query;

import com.minewaku.chatter.message.guild.api.query.ListInvitesUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.application.GuildViews;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.port.InviteRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import org.springframework.stereotype.Service;

@Service
public class ListInvitesService implements ListInvitesUseCase {

    private final GuildAccess access;
    private final InviteRepository invites;

    public ListInvitesService(GuildAccess access, InviteRepository invites) {
        this.access = access;
        this.invites = invites;
    }

    @Override
    public Result handle(Query query) {
        Guild guild = access.read(GuildId.of(query.guildId()), UserId.of(query.userId()), Action.MANAGE_INVITES);
        return new Result(invites.listInvites(guild.id()).stream().map(GuildViews::of).toList());
    }
}
