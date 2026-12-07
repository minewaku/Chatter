package com.minewaku.chatter.message.message.internal.port;

import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * The live realtime sessions of every user, shared by all instances. A session lives until {@code expiresAt} unless it
 * is touched again. Each call answers atomically whether it changed the user's status, so among concurrent calls only
 * one sees a given change and it is announced once.
 */
public interface PresenceStore {

    /** Records or extends the session; true when the user had no live session before. */
    boolean touch(UserId userId, String sessionKey, Instant expiresAt, Instant now);

    /** Forgets the session; true when it was the user's last live one. */
    boolean leave(UserId userId, String sessionKey, Instant now);

    /** Forgets up to {@code limit} sessions that expired; returns the users left without a live session. */
    List<UserId> expire(Instant now, int limit);

    /** Those of {@code userIds} with a live session. */
    Set<UserId> online(Collection<UserId> userIds, Instant now);
}
