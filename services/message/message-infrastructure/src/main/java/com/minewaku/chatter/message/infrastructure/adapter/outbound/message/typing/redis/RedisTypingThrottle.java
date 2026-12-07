package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.typing.redis;

import com.minewaku.chatter.message.message.internal.port.TypingThrottle;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Duration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** {@code SET NX} on {@code message:typing:{channel}:{user}} with the interval as time to live. */
@Component
public class RedisTypingThrottle implements TypingThrottle {

    static final String PREFIX = "message:typing:";

    private final StringRedisTemplate redis;

    RedisTypingThrottle(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public boolean tryAcquire(UserId userId, ChannelId channelId, Duration interval) {
        String key = PREFIX + channelId.value() + ":" + userId.value();
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, "1", interval));
    }
}
