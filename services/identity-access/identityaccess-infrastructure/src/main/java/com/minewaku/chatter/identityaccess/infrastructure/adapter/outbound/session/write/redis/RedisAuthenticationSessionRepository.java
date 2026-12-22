package com.minewaku.chatter.identityaccess.infrastructure.adapter.outbound.session.write.redis;

import com.minewaku.chatter.identityaccess.authentication.internal.model.AuthenticationSession;
import com.minewaku.chatter.identityaccess.authentication.internal.port.repository.AuthenticationSessionRepository;
import com.minewaku.chatter.identityaccess.infrastructure.adapter.outbound.session.SessionProperties;
import com.minewaku.chatter.identityaccess.infrastructure.integration.redis.RedisKeyProperties;
import com.minewaku.chatter.identityaccess.infrastructure.integration.redis.RedisScripts;
import com.minewaku.chatter.identityaccess.infrastructure.integration.redis.RedisTime;
import com.minewaku.chatter.identityaccess.infrastructure.security.JwtProperties;
import com.minewaku.chatter.identityaccess.infrastructure.security.TokenDigest;
import com.minewaku.chatter.identityaccess.user.internal.model.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

/**
 * Source of truth for refresh sessions. Every conditional change is one Lua script, so concurrent callers cannot
 * interleave. Keys expire at session expiry plus the configured retention so expired and revoked sessions stay
 * readable for that long.
 */
@Repository
public class RedisAuthenticationSessionRepository implements AuthenticationSessionRepository {

    private static final Logger log = LoggerFactory.getLogger(RedisAuthenticationSessionRepository.class);

    private static final DefaultRedisScript<Long> CREATE = RedisScripts.load("session-create.lua", Long.class);
    private static final DefaultRedisScript<Long> ROTATE = RedisScripts.load("session-rotate.lua", Long.class);
    private static final DefaultRedisScript<String> REVOKE_REUSED =
            RedisScripts.load("session-revoke-reused.lua", String.class);
    private static final DefaultRedisScript<Long> REVOKE_ONE = RedisScripts.load("session-revoke-one.lua", Long.class);
    private static final DefaultRedisScript<Long> REVOKE_MANY =
            RedisScripts.load("session-revoke-many.lua", Long.class);

    private final StringRedisTemplate redis;
    private final SessionRecordMapper mapper;
    private final long retentionMillis;
    private final String sessionKeyPrefix;
    private final String tokenKeyPrefix;
    private final String userKeyPrefix;
    private final String replacedKeyPrefix;
    private final String revocationKeyPrefix;
    private final String accessTokenTtlMillis;

    RedisAuthenticationSessionRepository(
            StringRedisTemplate redis,
            RedisKeyProperties keys,
            SessionProperties sessions,
            JwtProperties jwt,
            SessionRecordMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
        this.retentionMillis = sessions.retention().toMillis();
        this.sessionKeyPrefix = keys.keyPrefix() + "session:";
        this.tokenKeyPrefix = keys.keyPrefix() + "session:token:";
        this.userKeyPrefix = keys.keyPrefix() + "session:user:";
        this.replacedKeyPrefix = keys.keyPrefix() + "session:replaced:";
        this.revocationKeyPrefix = keys.keyPrefix() + "access-revoked:";
        this.accessTokenTtlMillis = Long.toString(jwt.accessTokenTtl().toMillis());
    }

    @Override
    public void create(AuthenticationSession session, String rawRefreshToken) {
        String digest = TokenDigest.sha256Hex(rawRefreshToken);
        SessionRecord record = mapper.toRecord(session, digest);

        List<Object> args = new ArrayList<>();
        args.add(record.sessionId());
        args.add(digest);
        args.add(Long.toString(record.issuedAt()));
        args.add(Long.toString(RedisTime.toMillisFloor(record.expiresAt()) + retentionMillis));
        record.toHash().forEach((field, value) -> {
            args.add(field);
            args.add(value);
        });

        redis.execute(
                CREATE,
                List.of(
                        sessionKeyPrefix + record.sessionId(),
                        tokenKeyPrefix + digest,
                        userKeyPrefix + record.userId()),
                args.toArray());
    }

    @Override
    public Optional<AuthenticationSession> findByPresentedToken(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return Optional.empty();
        }
        String sessionId = redis.opsForValue().get(tokenKeyPrefix + TokenDigest.sha256Hex(rawRefreshToken));
        return sessionId == null ? Optional.empty() : findBySessionId(sessionId);
    }

    @Override
    public Optional<AuthenticationSession> findBySessionId(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        Map<Object, Object> entries = redis.opsForHash().entries(sessionKeyPrefix + sessionId);
        if (entries.isEmpty()) {
            return Optional.empty();
        }
        Map<String, String> hash = new HashMap<>();
        entries.forEach((field, value) -> hash.put((String) field, (String) value));
        return Optional.of(mapper.toModel(SessionRecord.fromHash(sessionId, hash)));
    }

    @Override
    public boolean rotate(
            String sessionId, String presentedRefreshToken, String newRefreshToken, Instant now, Instant newExpiresAt) {
        if (presentedRefreshToken == null || presentedRefreshToken.isBlank()) {
            return false;
        }
        String newDigest = TokenDigest.sha256Hex(newRefreshToken);
        String presentedDigest = TokenDigest.sha256Hex(presentedRefreshToken);
        long keyExpiryMillis = RedisTime.toMillisFloor(RedisTime.toMicros(newExpiresAt)) + retentionMillis;
        long replacedExpiryMillis = RedisTime.toMillisFloor(RedisTime.toMicros(now)) + retentionMillis;
        Long result = redis.execute(
                ROTATE,
                List.of(
                        sessionKeyPrefix + sessionId,
                        tokenKeyPrefix + presentedDigest,
                        tokenKeyPrefix + newDigest,
                        replacedKeyPrefix + presentedDigest),
                sessionId,
                newDigest,
                micros(now),
                micros(newExpiresAt),
                Long.toString(keyExpiryMillis),
                userKeyPrefix,
                Long.toString(replacedExpiryMillis));
        return result != null && result == 1L;
    }

    @Override
    public boolean revokeByReplacedToken(String presentedRefreshToken, Instant now) {
        if (presentedRefreshToken == null || presentedRefreshToken.isBlank()) {
            return false;
        }
        String revoked = redis.execute(
                REVOKE_REUSED,
                List.of(replacedKeyPrefix + TokenDigest.sha256Hex(presentedRefreshToken)),
                sessionKeyPrefix,
                micros(now),
                revocationKeyPrefix,
                accessTokenTtlMillis);
        if (revoked == null) {
            return false;
        }
        int separator = revoked.indexOf(':');
        log.warn(
                "Refresh reuse detected: session revoked reason=refresh-reuse sessionId={} userId={}",
                revoked.substring(separator + 1),
                revoked.substring(0, separator));
        return true;
    }

    @Override
    public boolean revokeBySessionId(UserId userId, String sessionId, Instant now) {
        Long result = redis.execute(
                REVOKE_ONE,
                List.of(sessionKeyPrefix + sessionId),
                Long.toString(userId.value()),
                micros(now),
                sessionId,
                revocationKeyPrefix,
                accessTokenTtlMillis);
        return result != null && result == 1L;
    }

    @Override
    public int revokeOtherSessions(UserId userId, String currentSessionId, Instant now) {
        return revokeMany(userId, currentSessionId, now);
    }

    @Override
    public int revokeAllByUserId(UserId userId, Instant now) {
        return revokeMany(userId, "", now);
    }

    private int revokeMany(UserId userId, String keepSessionId, Instant now) {
        Long result = redis.execute(
                REVOKE_MANY,
                List.of(userKeyPrefix + userId.value()),
                sessionKeyPrefix,
                keepSessionId,
                micros(now),
                Long.toString(userId.value()),
                revocationKeyPrefix,
                accessTokenTtlMillis);
        return result == null ? 0 : result.intValue();
    }

    private static String micros(Instant instant) {
        return Long.toString(RedisTime.toMicros(instant));
    }
}
