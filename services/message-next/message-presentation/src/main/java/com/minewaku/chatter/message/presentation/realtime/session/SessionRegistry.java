package com.minewaku.chatter.message.presentation.realtime.session;

import com.minewaku.chatter.message.presentation.realtime.session.RealtimeSession.PendingChange;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * The open sessions of this instance, by guild and by user (research R16). Message and guild-wide events go to
 * {@link #ofGuild}; a membership change of a user goes through {@link #addGuild} and {@link #removeGuild}, which keep
 * both maps in step.
 *
 * <p>Race at {@code IDENTIFY}: the session is listed under its user before its guilds are read, so a membership change
 * arriving meanwhile is queued on the session; the queue is then replayed on the snapshot. Add and remove are
 * idempotent and one guild's changes arrive in order, so replaying a change the snapshot already holds ends in the
 * right state. Every change of a session's guilds, and of its entries in {@code byGuild}, happens under the session's
 * monitor, so a removal cannot slip between the snapshot and its registration.
 */
@Component
public class SessionRegistry {

    private final Set<RealtimeSession> all = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<Long, Set<RealtimeSession>> byUser = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Set<RealtimeSession>> byGuild = new ConcurrentHashMap<>();

    public void opened(RealtimeSession session) {
        all.add(session);
    }

    /**
     * Lists the session under {@code userId}, reads its guilds with {@code guildIds} and registers it under them.
     * Returns the guilds the session ended up with, or null when it was identified already or closed meanwhile. When
     * {@code guildIds} throws, the session is taken off the user and the exception propagates.
     */
    public Set<Long> identify(RealtimeSession session, long userId, Supplier<Collection<Long>> guildIds) {
        synchronized (session) {
            if (!session.beginIdentify(userId)) {
                return null;
            }
        }
        add(byUser, userId, session);
        Collection<Long> snapshot;
        try {
            snapshot = guildIds.get();
        } catch (RuntimeException e) {
            closed(session);
            throw e;
        }
        synchronized (session) {
            if (!session.finishIdentify(Set.copyOf(snapshot))) {
                remove(byUser, userId, session); // closed meanwhile; closed() may have run before the add above
                return null;
            }
            Set<Long> guilds = session.guildIds();
            guilds.forEach(guildId -> add(byGuild, guildId, session));
            return guilds;
        }
    }

    /** The user's ready sessions that were not in the guild and now are; they are to be told. */
    public List<RealtimeSession> addGuild(long userId, long guildId) {
        return change(userId, new PendingChange(guildId, true));
    }

    /** The user's ready sessions that were in the guild and no longer are; they are to be told. */
    public List<RealtimeSession> removeGuild(long userId, long guildId) {
        return change(userId, new PendingChange(guildId, false));
    }

    /** Takes the guild away from every session in it, as when the guild is deleted; returns those sessions. */
    public List<RealtimeSession> dropGuild(long guildId) {
        return ofGuild(guildId).stream()
                .filter(session -> {
                    synchronized (session) {
                        boolean changed = session.change(new PendingChange(guildId, false));
                        remove(byGuild, guildId, session);
                        return changed;
                    }
                })
                .toList();
    }

    public void closed(RealtimeSession session) {
        all.remove(session);
        synchronized (session) {
            long userId = session.userId();
            boolean identified = session.isIdentified();
            Set<Long> former = session.markClosed();
            if (identified) {
                remove(byUser, userId, session);
            }
            former.forEach(guildId -> remove(byGuild, guildId, session));
        }
    }

    public Collection<RealtimeSession> ofGuild(long guildId) {
        return byGuild.getOrDefault(guildId, Set.of());
    }

    public Collection<RealtimeSession> ofUser(long userId) {
        return byUser.getOrDefault(userId, Set.of());
    }

    public Collection<RealtimeSession> all() {
        return all;
    }

    private List<RealtimeSession> change(long userId, PendingChange change) {
        return ofUser(userId).stream()
                .filter(session -> {
                    synchronized (session) {
                        if (!session.change(change)) {
                            return false;
                        }
                        if (change.added()) {
                            add(byGuild, change.guildId(), session);
                        } else {
                            remove(byGuild, change.guildId(), session);
                        }
                        return true;
                    }
                })
                .toList();
    }

    private static void add(ConcurrentHashMap<Long, Set<RealtimeSession>> map, long key, RealtimeSession session) {
        map.compute(key, (ignored, sessions) -> {
            Set<RealtimeSession> set = sessions == null ? ConcurrentHashMap.newKeySet() : sessions;
            set.add(session);
            return set;
        });
    }

    private static void remove(ConcurrentHashMap<Long, Set<RealtimeSession>> map, long key, RealtimeSession session) {
        map.computeIfPresent(key, (ignored, sessions) -> {
            sessions.remove(session);
            return sessions.isEmpty() ? null : sessions;
        });
    }
}
