package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.RequestChannelPurgeUseCase;
import com.minewaku.chatter.message.message.internal.model.ChannelPurge;
import com.minewaku.chatter.message.message.internal.port.repository.ChannelPurgeRepository;
import com.minewaku.chatter.message.shared.model.ChannelId;
import java.time.Clock;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Records a deleted channel for purging, due one grace period from now. Joins the caller's transaction, so the record
 * exists exactly when the channel deletion is committed.
 */
@Service
public class RequestChannelPurgeService implements RequestChannelPurgeUseCase {

    private final ChannelPurgeRepository purges;
    private final AttachmentPolicy policy;
    private final Clock clock;

    public RequestChannelPurgeService(ChannelPurgeRepository purges, AttachmentPolicy policy, Clock clock) {
        this.purges = purges;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public Result handle(Command command) {
        Objects.requireNonNull(command.channelCreatedAt(), "channel created at must not be null");
        purges.insert(new ChannelPurge(
                ChannelId.of(command.channelId()),
                command.channelCreatedAt(),
                clock.instant().plus(policy.grace())));
        return new Result();
    }
}
