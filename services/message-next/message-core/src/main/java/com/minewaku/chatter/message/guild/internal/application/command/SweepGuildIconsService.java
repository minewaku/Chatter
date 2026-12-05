package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.SweepGuildIconsUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildIconPolicy;
import com.minewaku.chatter.message.guild.internal.model.GuildIconUpload;
import com.minewaku.chatter.message.guild.internal.port.GuildIconStorage;
import com.minewaku.chatter.message.guild.internal.port.GuildIconUploadRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Handles the due ledger rows, each in its own transaction under a lock other workers skip. The guild decides: when it
 * exists and its icon is this file, only the row goes; otherwise the file is deleted, then the row. A failed call
 * postpones the row so it is neither lost nor holding up the rows behind it.
 */
@Service
public class SweepGuildIconsService implements SweepGuildIconsUseCase {

    private static final Logger log = LoggerFactory.getLogger(SweepGuildIconsService.class);

    private enum Outcome {
        DELETED,
        KEPT,
        FAILED
    }

    private final GuildIconUploadRepository uploads;
    private final GuildRepository guilds;
    private final GuildIconStorage storage;
    private final GuildIconPolicy policy;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public SweepGuildIconsService(
            GuildIconUploadRepository uploads,
            GuildRepository guilds,
            GuildIconStorage storage,
            GuildIconPolicy policy,
            Clock clock,
            TransactionTemplate transaction) {
        this.uploads = uploads;
        this.guilds = guilds;
        this.storage = storage;
        this.policy = policy;
        this.clock = clock;
        this.transaction = transaction;
    }

    @Override
    public Result handle(Command command) {
        int deleted = 0;
        int kept = 0;
        int failed = 0;
        Instant now = clock.instant();
        for (int handled = 0; handled < policy.sweepBatchSize(); handled++) {
            Outcome outcome = transaction.execute(status -> sweepOne(now));
            if (outcome == null) {
                break;
            }
            switch (outcome) {
                case DELETED -> deleted++;
                case KEPT -> kept++;
                case FAILED -> failed++;
            }
        }
        return new Result(deleted, kept, failed);
    }

    /** Null when no row is due. */
    private Outcome sweepOne(Instant now) {
        GuildIconUpload row = uploads.lockNextDue(now).orElse(null);
        if (row == null) {
            return null;
        }
        try {
            boolean current = guilds.find(row.guildId())
                    .map(guild -> row.imageId().equals(guild.icon()))
                    .orElse(false);
            if (!current) {
                storage.delete(row.guildId(), row.imageId());
            }
            uploads.delete(row.imageId());
            return current ? Outcome.KEPT : Outcome.DELETED;
        } catch (RuntimeException e) {
            uploads.postpone(row.imageId(), now.plus(policy.sweepRetryDelay()));
            log.error(
                    "guild icon sweep failed, will retry imageId={} guildId={}",
                    row.imageId().value(),
                    row.guildId().value(),
                    e);
            return Outcome.FAILED;
        }
    }
}
