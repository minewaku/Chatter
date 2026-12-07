package com.minewaku.chatter.message.infrastructure.adapter.outbound.channel.membership.jdbc;

import com.minewaku.chatter.message.message.internal.port.ChannelAccess;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiPredicate;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Remembered access per (user, channel), each for at most {@code ttl}. Only access that lets the user in is kept, so a
 * user who joins is never held back by a remembered "no".
 *
 * <p>A lookup that ran while something was forgotten must not store what it read, because it may have read the state
 * from before the change. Every forget therefore moves {@code epoch} first; a lookup stores its answer only if the
 * epoch did not move while it read, and checks again after storing, removing its entry if a forget slipped in between.
 * Because the forget moves the epoch before it scans, either the lookup sees the move or the scan sees the entry.
 */
final class AccessMemory {

    record Key(long userId, long channelId) {}

    private record Entry(ChannelAccess access, long expiresAt) {}

    private final Map<Key, Entry> entries = new ConcurrentHashMap<>();
    private final AtomicLong epoch = new AtomicLong();
    private final long ttlNanos;
    private final int maxEntries;
    private final LongSupplier nanoTime;
    private volatile boolean enabled;

    AccessMemory(Duration ttl, int maxEntries, LongSupplier nanoTime) {
        if (ttl.isNegative() || ttl.isZero() || maxEntries <= 0) {
            throw new IllegalArgumentException("ttl and max entries must be positive");
        }
        this.ttlNanos = ttl.toNanos();
        this.maxEntries = maxEntries;
        this.nanoTime = nanoTime;
    }

    ChannelAccess get(Key key, Supplier<ChannelAccess> lookup) {
        Entry entry = entries.get(key);
        long now = nanoTime.getAsLong();
        if (entry != null && entry.expiresAt() - now > 0) {
            return entry.access();
        }
        long seen = epoch.get();
        ChannelAccess access = lookup.get();
        if (!access.canPost() || !enabled || seen != epoch.get()) {
            return access;
        }
        if (entries.size() >= maxEntries) {
            entries.clear(); // refilled by the next lookups
        }
        Entry stored = new Entry(access, now + ttlNanos);
        entries.put(key, stored);
        if (seen != epoch.get()) {
            entries.remove(key, stored);
        }
        return access;
    }

    void forget(BiPredicate<Key, ChannelAccess> matches) {
        epoch.incrementAndGet();
        entries.entrySet().removeIf(e -> matches.test(e.getKey(), e.getValue().access()));
    }

    void disable() {
        enabled = false;
        epoch.incrementAndGet();
        entries.clear();
    }

    void enable() {
        epoch.incrementAndGet();
        enabled = true;
    }

    int size() {
        return entries.size();
    }
}
