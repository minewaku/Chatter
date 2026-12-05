package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.UnbanMemberUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.port.BanRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Nothing is announced: the user is not a member, so no session holds the guild. */
@Service
public class UnbanMemberService implements UnbanMemberUseCase {

    private final GuildAccess access;
    private final BanRepository bans;

    public UnbanMemberService(GuildAccess access, BanRepository bans) {
        this.access = access;
        this.bans = bans;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        Guild guild = access.lock(GuildId.of(command.guildId()), UserId.of(command.userId()), Action.MANAGE_MEMBERS);
        return new Result(bans.deleteBan(guild.id(), UserId.of(command.targetId())));
    }
}
