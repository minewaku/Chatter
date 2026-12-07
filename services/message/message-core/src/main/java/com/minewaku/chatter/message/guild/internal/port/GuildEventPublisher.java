package com.minewaku.chatter.message.guild.internal.port;

import com.minewaku.chatter.message.guild.internal.model.GuildEvent;

/**
 * Announces guild changes through a transactional outbox (research R16, R17). Must be called inside the transaction
 * of the change: the announcement is committed, or rolled back, with it.
 */
public interface GuildEventPublisher {

    void publish(GuildEvent event);
}
