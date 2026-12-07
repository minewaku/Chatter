package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.message.api.command.SweepPresenceUseCase;
import com.minewaku.chatter.message.message.internal.model.PresenceStatus;
import com.minewaku.chatter.message.message.internal.port.PresenceStore;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Forgets expired sessions and announces the users they leave offline. The store hands each expired session to one
 * caller only, so instances sweeping at once announce each user once.
 */
@Service
public class SweepPresenceService implements SweepPresenceUseCase {

    private final PresenceStore store;
    private final PresenceAnnouncer announcer;
    private final PresencePolicy policy;
    private final Clock clock;

    public SweepPresenceService(PresenceStore store, PresenceAnnouncer announcer, PresencePolicy policy, Clock clock) {
        this.store = store;
        this.announcer = announcer;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public Result handle(Command command) {
        List<UserId> offline = store.expire(clock.instant(), policy.sweepBatchSize());
        offline.forEach(userId -> announcer.announce(userId, PresenceStatus.OFFLINE));
        return new Result(offline.size());
    }
}
