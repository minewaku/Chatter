package com.minewaku.chatter.message.shared.port;

/**
 * Unique, time-ordered, positive {@code long} ids for guilds and channels (spec 015 research R17). They come from the
 * same generator as message ids, so the ids of one instance never collide whatever they name.
 */
public interface LongIdGenerator {

    long nextLong();
}
