package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.dedup.redis;

import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.SendNonce;
import com.minewaku.chatter.message.message.internal.port.SendDeduplication;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Nonce reservations in the shared Redis, under {@code message:nonce:{channel}:{author}:{nonce}}. {@code SET NX} with a
 * time to live makes the reservation atomic; after the time to live a nonce can be used again.
 */
@Component
public class RedisSendDeduplication implements SendDeduplication {

    static final String PREFIX = "message:nonce:";

    private final StringRedisTemplate redis;
    private final Duration ttl;

    RedisSendDeduplication(StringRedisTemplate redis, @Value("${message.sends.nonce-ttl:PT10M}") Duration ttl) {
        this.redis = redis;
        this.ttl = ttl;
    }

    @Override
    public Optional<MessageId> reserve(ChannelId channelId, UserId authorId, SendNonce nonce, MessageId candidate) {
        String key = PREFIX + channelId.value() + ":" + authorId.value() + ":" + nonce.value();
        String value = Long.toString(candidate.value());
        for (int attempt = 0; attempt < 2; attempt++) {
            if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, value, ttl))) {
                return Optional.empty();
            }
            String earlier = redis.opsForValue().get(key);
            if (earlier != null) {
                return Optional.of(MessageId.of(Long.parseLong(earlier)));
            }
            // the earlier reservation expired between the two calls: try to take it again
        }
        throw new IllegalStateException("the nonce reservation kept changing");
    }
}
