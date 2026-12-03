package com.minewaku.chatter.message.shared.port;

/** Unique, time-ordered ids in text form (UUIDv7). */
public interface UniqueStringIdGenerator {

    String nextId();
}
