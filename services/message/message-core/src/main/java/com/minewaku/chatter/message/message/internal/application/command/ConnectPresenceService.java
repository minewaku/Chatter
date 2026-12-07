package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.ConnectPresenceUseCase;
import com.minewaku.chatter.message.message.internal.model.PresenceStatus;
import com.minewaku.chatter.message.message.internal.port.PresenceStore;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;

/** Keeps a session alive for one more session lifetime; the first live session of a user announces them online. */
@Service
public class ConnectPresenceService implements ConnectPresenceUseCase {

    private final PresenceStore store;
    private final PresenceAnnouncer announcer;
    private final PresencePolicy policy;
    private final Clock clock;

    public ConnectPresenceService(
            PresenceStore store, PresenceAnnouncer announcer, PresencePolicy policy, Clock clock) {
        this.store = store;
        this.announcer = announcer;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public Result handle(Command command) {
        UserId userId = UserId.of(command.userId());
        String sessionKey = PresenceSessions.key(command.sessionKey());
        Instant now = clock.instant();
        boolean cameOnline = store.touch(userId, sessionKey, now.plus(policy.sessionLifetime()), now);
        if (cameOnline) {
            announcer.announce(userId, PresenceStatus.ONLINE);
        }
        return new Result(cameOnline);
    }
}
