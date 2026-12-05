package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.RevokeInviteUseCase;
import com.minewaku.chatter.message.guild.api.exception.InviteNotFoundException;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.model.Invite;
import com.minewaku.chatter.message.guild.internal.model.InviteCode;
import com.minewaku.chatter.message.guild.internal.port.InviteRepository;
import com.minewaku.chatter.message.shared.model.UserId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RevokeInviteService implements RevokeInviteUseCase {

    private final GuildAccess access;
    private final InviteRepository invites;

    public RevokeInviteService(GuildAccess access, InviteRepository invites) {
        this.access = access;
        this.invites = invites;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        InviteCode code = InviteCode.of(command.code());
        Invite invite = invites.find(code).orElseThrow(InviteNotFoundException::new);
        access.lock(invite.guildId(), UserId.of(command.userId()), Action.MANAGE_INVITES);
        invites.delete(code);
        return new Result();
    }
}
