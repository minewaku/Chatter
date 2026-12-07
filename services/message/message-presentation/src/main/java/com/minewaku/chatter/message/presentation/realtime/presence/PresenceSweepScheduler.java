package com.minewaku.chatter.message.presentation.realtime.presence;

import com.minewaku.chatter.message.message.api.command.SweepPresenceUseCase;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Finds sessions that stopped renewing, as after an instance crashed, and shows their users offline. Runs on every
 * instance; the store gives each expired session to one of them.
 */
@Component
@RequiredArgsConstructor
public class PresenceSweepScheduler {

    private static final Logger log = LoggerFactory.getLogger(PresenceSweepScheduler.class);

    private final SweepPresenceUseCase sweep;

    @Scheduled(
            fixedDelayString = "${message.presence.sweep-interval:PT15S}",
            initialDelayString = "${message.presence.sweep-interval:PT15S}")
    public void sweepPresence() {
        try {
            var result = sweep.handle(new SweepPresenceUseCase.Command());
            if (result.wentOffline() > 0) {
                log.info("presence sweep wentOffline={}", result.wentOffline());
            }
        } catch (Exception e) {
            log.error("presence sweep failed", e);
        }
    }
}
