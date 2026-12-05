package com.minewaku.chatter.message.presentation.guild.scheduling;

import com.minewaku.chatter.message.guild.api.command.SweepGuildIconsUseCase;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs the guild icon sweep on a schedule; a failure is logged and never stops the schedule. */
@Component
@RequiredArgsConstructor
public class GuildIconMaintenanceScheduler {

    private static final Logger log = LoggerFactory.getLogger(GuildIconMaintenanceScheduler.class);

    private final SweepGuildIconsUseCase sweep;

    @Scheduled(
            fixedDelayString = "${message.guild-icons.sweep.interval:PT1M}",
            initialDelayString = "${message.guild-icons.sweep.interval:PT1M}")
    public void sweepIcons() {
        try {
            var result = sweep.handle(new SweepGuildIconsUseCase.Command());
            if (result.deleted() + result.kept() + result.failed() > 0) {
                log.info("guild icon sweep deleted={} kept={} failed={}", result.deleted(), result.kept(), result.failed());
            }
        } catch (Exception e) {
            log.error("guild icon sweep failed", e);
        }
    }
}
