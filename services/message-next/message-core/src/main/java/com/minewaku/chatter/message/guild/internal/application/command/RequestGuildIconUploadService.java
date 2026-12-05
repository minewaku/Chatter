package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.RequestGuildIconUploadUseCase;
import com.minewaku.chatter.message.guild.api.exception.GuildIconRejectedException;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildIconPolicy;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildIconUpload;
import com.minewaku.chatter.message.guild.internal.port.GuildIconStorage;
import com.minewaku.chatter.message.guild.internal.port.GuildIconStorage.IconUploadTicket;
import com.minewaku.chatter.message.guild.internal.port.GuildIconUploadRepository;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.ImageId;
import com.minewaku.chatter.message.shared.model.UserId;
import com.minewaku.chatter.message.shared.port.UniqueStringIdGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The ledger row is written before the ticket is signed, so every file that can arrive has a row. Signing makes no
 * network call, and the client learns the address only after the transaction committed.
 */
@Service
public class RequestGuildIconUploadService implements RequestGuildIconUploadUseCase {

    private final GuildAccess access;
    private final GuildIconUploadRepository uploads;
    private final GuildIconStorage storage;
    private final GuildIconPolicy policy;
    private final UniqueStringIdGenerator ids;
    private final Clock clock;

    public RequestGuildIconUploadService(
            GuildAccess access,
            GuildIconUploadRepository uploads,
            GuildIconStorage storage,
            GuildIconPolicy policy,
            UniqueStringIdGenerator ids,
            Clock clock) {
        this.access = access;
        this.uploads = uploads;
        this.storage = storage;
        this.policy = policy;
        this.ids = ids;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        policy.checkRequest(command.contentType(), command.size()).ifPresent(reason -> {
            throw new GuildIconRejectedException(reason);
        });
        Guild guild = access.read(GuildId.of(command.guildId()), UserId.of(command.userId()), Action.MANAGE_GUILD);
        Instant now = clock.instant();
        GuildIconUpload upload =
                GuildIconUpload.issue(ImageId.of(ids.nextId()), guild.id(), now, policy.ticketLifetime(), policy.grace());
        uploads.insert(upload);

        IconUploadTicket ticket = storage.issueUpload(
                guild.id(),
                upload.imageId(),
                command.contentType(),
                command.size(),
                Duration.between(now, upload.expiresAt()));
        return new Result(
                upload.imageId().value().toString(),
                ticket.url(),
                ticket.method(),
                ticket.headers(),
                ticket.fields(),
                upload.expiresAt());
    }
}
