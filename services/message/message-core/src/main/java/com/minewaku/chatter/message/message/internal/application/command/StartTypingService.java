package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.StartTypingUseCase;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException.Reason;
import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.RealtimeSignalPublisher;
import com.minewaku.chatter.message.message.internal.port.TypingThrottle;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Announces that a member is typing in a channel, at most once per typing interval for the pair, so a client that
 * repeats the call while typing costs one Redis call and not a fan-out. A failure to throttle or announce is logged and
 * not reported: typing is a hint.
 */
@Service
public class StartTypingService implements StartTypingUseCase {

    private static final Logger log = LoggerFactory.getLogger(StartTypingService.class);

    private final ChannelMembership membership;
    private final TypingThrottle throttle;
    private final RealtimeSignalPublisher signals;
    private final PresencePolicy policy;
    private final Clock clock;

    public StartTypingService(
            ChannelMembership membership,
            TypingThrottle throttle,
            RealtimeSignalPublisher signals,
            PresencePolicy policy,
            Clock clock) {
        this.membership = membership;
        this.throttle = throttle;
        this.signals = signals;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public Result handle(Command command) {
        UserId userId = UserId.of(command.userId());
        ChannelId channelId = ChannelId.of(command.channelId());
        ChannelAccess access = membership.accessOf(userId, channelId);
        if (!access.canPost()) {
            throw new MessageAccessDeniedException(Reason.NOT_A_MEMBER);
        }
        try {
            if (!throttle.tryAcquire(userId, channelId, policy.typingInterval())) {
                return new Result(false);
            }
            signals.typingStarted(access.guildId(), channelId, userId, clock.instant());
            return new Result(true);
        } catch (RuntimeException e) {
            log.warn("typing not announced channelId={}", channelId.value(), e);
            return new Result(false);
        }
    }
}
