package com.minewaku.chatter.message.infrastructure.adapter.outbound.message.presence.redis;

import com.minewaku.chatter.message.message.internal.port.PresenceStore;
import com.minewaku.chatter.message.shared.model.UserId;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Live sessions in the shared Redis, in two sorted sets scored by expiry in epoch milliseconds:
 *
 * <ul>
 *   <li>{@code message:presence:user:{userId}}, member = session key: a user's sessions;
 *   <li>{@code message:presence:sessions}, member = {@code {userId}:{sessionKey}}: every session, for the sweep.
 * </ul>
 *
 * Each change is one Lua script, so whether it changed the user's status is decided atomically: of concurrent calls,
 * one sees the change. A script also drops the user's sessions that expired, so a status is never held up by a session
 * the sweep has not reached yet. A user's key lives a while past its latest session, so the sweep, not Redis, finds the
 * user's last session gone and announces them offline. The scripts touch keys they compute themselves, which is fine on
 * the single shared Redis and would need hash tags on a cluster.
 */
@Component
public class RedisPresenceStore implements PresenceStore {

    static final String USER_PREFIX = "message:presence:user:";
    static final String SESSIONS = "message:presence:sessions";

    /** How long a user's key outlives its latest session, so the sweep still finds the sessions in it. */
    static final Duration KEY_SLACK = Duration.ofMinutes(10);

    private static final RedisScript<Long> TOUCH = new DefaultRedisScript<>(
            """
            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', ARGV[1])
            local before = redis.call('ZCARD', KEYS[1])
            redis.call('ZADD', KEYS[1], ARGV[2], ARGV[3])
            redis.call('PEXPIRE', KEYS[1], ARGV[5])
            redis.call('ZADD', KEYS[2], ARGV[2], ARGV[4])
            if before == 0 then return 1 end
            return 0
            """,
            Long.class);

    private static final RedisScript<Long> LEAVE = new DefaultRedisScript<>(
            """
            redis.call('ZREM', KEYS[2], ARGV[3])
            local removed = redis.call('ZREM', KEYS[1], ARGV[2])
                + redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', ARGV[1])
            if removed > 0 and redis.call('ZCARD', KEYS[1]) == 0 then return 1 end
            return 0
            """,
            Long.class);

    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> EXPIRE = new DefaultRedisScript<>(
            """
            local due = redis.call('ZRANGEBYSCORE', KEYS[1], '-inf', ARGV[1], 'LIMIT', 0, ARGV[2])
            local offline = {}
            for _, member in ipairs(due) do
              redis.call('ZREM', KEYS[1], member)
              local sep = string.find(member, ':', 1, true)
              if sep then
                local user = string.sub(member, 1, sep - 1)
                local key = ARGV[3] .. user
                local removed = redis.call('ZREM', key, string.sub(member, sep + 1))
                  + redis.call('ZREMRANGEBYSCORE', key, '-inf', ARGV[1])
                if removed > 0 and redis.call('ZCARD', key) == 0 then table.insert(offline, user) end
              end
            end
            return offline
            """,
            List.class);

    private final StringRedisTemplate redis;

    RedisPresenceStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public boolean touch(UserId userId, String sessionKey, Instant expiresAt, Instant now) {
        long keyLifetime = Duration.between(now, expiresAt).plus(KEY_SLACK).toMillis();
        Long cameOnline = redis.execute(
                TOUCH,
                List.of(userKey(userId), SESSIONS),
                millis(now),
                millis(expiresAt),
                sessionKey,
                member(userId, sessionKey),
                Long.toString(keyLifetime));
        return cameOnline != null && cameOnline == 1;
    }

    @Override
    public boolean leave(UserId userId, String sessionKey, Instant now) {
        Long wentOffline = redis.execute(
                LEAVE, List.of(userKey(userId), SESSIONS), millis(now), sessionKey, member(userId, sessionKey));
        return wentOffline != null && wentOffline == 1;
    }

    @Override
    public List<UserId> expire(Instant now, int limit) {
        List<?> users = redis.execute(EXPIRE, List.of(SESSIONS), millis(now), Integer.toString(limit), USER_PREFIX);
        if (users == null) {
            return List.of();
        }
        List<UserId> offline = new ArrayList<>(users.size());
        for (Object user : users) {
            offline.add(UserId.of(Long.parseLong(user.toString())));
        }
        return offline;
    }

    @Override
    public Set<UserId> online(Collection<UserId> userIds, Instant now) {
        if (userIds.isEmpty()) {
            return Set.of();
        }
        List<UserId> asked = List.copyOf(userIds);
        double from = now.toEpochMilli() + 1;
        List<Object> counts = redis.executePipelined((RedisCallback<Object>) connection -> {
            count(connection, asked, from);
            return null;
        });
        Set<UserId> online = new HashSet<>();
        for (int i = 0; i < asked.size(); i++) {
            if (counts.get(i) instanceof Long count && count > 0) {
                online.add(asked.get(i));
            }
        }
        return online;
    }

    private static void count(RedisConnection connection, List<UserId> userIds, double from) {
        for (UserId userId : userIds) {
            connection.zSetCommands()
                    .zCount(userKey(userId).getBytes(StandardCharsets.UTF_8), from, Double.POSITIVE_INFINITY);
        }
    }

    static String userKey(UserId userId) {
        return USER_PREFIX + userId.value();
    }

    private static String member(UserId userId, String sessionKey) {
        return userId.value() + ":" + sessionKey;
    }

    private static String millis(Instant instant) {
        return Long.toString(instant.toEpochMilli());
    }
}
