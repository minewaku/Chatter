package com.minewaku.chatter.message.message.internal.application.command;

import com.minewaku.chatter.message.guild.api.query.ListMyGuildsUseCase;
import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.message.internal.model.PresenceStatus;
import com.minewaku.chatter.message.message.internal.port.RealtimeSignalPublisher;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Tells the guilds of a user that their status changed. Best effort: a failure is logged, and the change is still
 * visible to the presence query.
 */
@Component
public class PresenceAnnouncer {

    private static final Logger log = LoggerFactory.getLogger(PresenceAnnouncer.class);

    private final ListMyGuildsUseCase myGuilds;
    private final RealtimeSignalPublisher signals;

    public PresenceAnnouncer(ListMyGuildsUseCase myGuilds, RealtimeSignalPublisher signals) {
        this.myGuilds = myGuilds;
        this.signals = signals;
    }

    void announce(UserId userId, PresenceStatus status) {
        try {
            List<GuildId> guildIds = myGuilds.handle(new ListMyGuildsUseCase.Query(userId.value())).guilds().stream()
                    .map(GuildView::id)
                    .map(GuildId::of)
                    .toList();
            if (!guildIds.isEmpty()) {
                signals.presenceChanged(userId, status, guildIds);
            }
        } catch (RuntimeException e) {
            log.warn("presence not announced userId={} status={}", userId.value(), status, e);
        }
    }
}
