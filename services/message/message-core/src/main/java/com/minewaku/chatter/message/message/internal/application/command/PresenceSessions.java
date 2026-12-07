package com.minewaku.chatter.message.message.internal.application.command;

/** Checks a session key: it names a socket of some instance and is never client input. */
final class PresenceSessions {

    static final int MAX_LENGTH = 128;

    private PresenceSessions() {}

    static String key(String sessionKey) {
        if (sessionKey == null || sessionKey.isBlank() || sessionKey.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("session key must be 1 to " + MAX_LENGTH + " characters");
        }
        return sessionKey;
    }
}
