package com.minewaku.chatter.message.guild.internal.application.query;

import com.minewaku.chatter.message.guild.api.query.ListMembersUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.application.GuildViews;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.port.MemberRepository;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import org.springframework.stereotype.Service;

@Service
public class ListMembersService implements ListMembersUseCase {

    private final GuildAccess access;
    private final MemberRepository members;

    public ListMembersService(GuildAccess access, MemberRepository members) {
        this.access = access;
        this.members = members;
    }

    @Override
    public Result handle(Query query) {
        int limit = query.limit() == null ? DEFAULT_LIMIT : query.limit();
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new InvalidValueException("limit", "members_limit", "The limit must be 1 to 1000.");
        }
        UserId after = query.after() == null ? null : UserId.of(query.after());
        Guild guild = access.read(GuildId.of(query.guildId()), UserId.of(query.userId()), Action.VIEW);
        return new Result(members.page(guild.id(), after, limit).stream()
                .map(member -> GuildViews.of(member, guild))
                .toList());
    }
}
