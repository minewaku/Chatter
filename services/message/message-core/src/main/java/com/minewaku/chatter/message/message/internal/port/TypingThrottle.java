package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Duration;

/** Lets one typing announcement per user and channel through in each interval, across instances. */
public interface TypingThrottle {

    /** True when no announcement for the pair went through in the last {@code interval}; it is then taken. */
    boolean tryAcquire(UserId userId, ChannelId channelId, Duration interval);
}
