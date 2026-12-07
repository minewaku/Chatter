package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.DisconnectPresenceUseCase;
import com.minewaku.chatter.message.message.internal.model.PresenceStatus;
import com.minewaku.chatter.message.message.internal.port.PresenceStore;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import org.springframework.stereotype.Service;

/** Forgets a closed session; the user's last one announces them offline. */
@Service
public class DisconnectPresenceService implements DisconnectPresenceUseCase {

    private final PresenceStore store;
    private final PresenceAnnouncer announcer;
    private final Clock clock;

    public DisconnectPresenceService(PresenceStore store, PresenceAnnouncer announcer, Clock clock) {
        this.store = store;
        this.announcer = announcer;
        this.clock = clock;
    }

    @Override
    public Result handle(Command command) {
        UserId userId = UserId.of(command.userId());
        boolean wentOffline = store.leave(userId, PresenceSessions.key(command.sessionKey()), clock.instant());
        if (wentOffline) {
            announcer.announce(userId, PresenceStatus.OFFLINE);
        }
        return new Result(wentOffline);
    }
}
