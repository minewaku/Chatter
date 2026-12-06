package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.ApplyMembershipChangeUseCase;
import com.minewaku.chatter.message.message.internal.port.ChannelAccessCache;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.util.Objects;
import org.springframework.stereotype.Service;

/** Drops remembered channel access when the guild context announces a change (research R19). */
@Service
public class ApplyMembershipChangeService implements ApplyMembershipChangeUseCase {

    private final ChannelAccessCache cache;

    public ApplyMembershipChangeService(ChannelAccessCache cache) {
        this.cache = cache;
    }

    @Override
    public Result handle(Command command) {
        Objects.requireNonNull(command, "command must not be null");
        switch (command) {
            case MemberChanged c -> cache.forgetMember(GuildId.of(c.guildId()), UserId.of(c.userId()));
            case ChannelDeleted c -> cache.forgetChannel(ChannelId.of(c.channelId()));
            case GuildDeleted c -> cache.forgetGuild(GuildId.of(c.guildId()));
            case FeedStopped c -> cache.suspend();
            case FeedStarted c -> cache.resume();
        }
        return new Result();
    }
}
