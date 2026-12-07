package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.CommitGuildIconUseCase;
import com.minewaku.chatter.message.guild.api.exception.GuildIconRejectedException;
import com.minewaku.chatter.message.guild.api.exception.GuildIconRejectedException.Reason;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildIconPolicy;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.application.GuildViews;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.GuildEvent.GuildUpdated;
import com.minewaku.chatter.message.guild.internal.model.GuildIconUpload;
import com.minewaku.chatter.message.guild.internal.port.ChannelRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildEventPublisher;
import com.minewaku.chatter.message.guild.internal.port.GuildIconStorage;
import com.minewaku.chatter.message.guild.internal.port.GuildIconUploadRepository;
import com.minewaku.chatter.message.guild.internal.port.GuildRepository;
import com.minewaku.chatter.message.shared.image.ImageSniffer;
import com.minewaku.chatter.message.shared.image.SniffedImage;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.ImageId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Makes an uploaded file the guild's icon (research R18). The one storage call, reading the file's first bytes, runs
 * before the transaction, so a failure there changes nothing. Under the guild lock the ticket becomes current, the
 * guild's other tickets are discarded, the former icon is retired and the change is announced, all or nothing. This
 * service never deletes a file; the sweeper does, once the ledger says so.
 */
@Service
public class CommitGuildIconService implements CommitGuildIconUseCase {

    private final GuildAccess access;
    private final GuildRepository guilds;
    private final ChannelRepository channels;
    private final GuildIconUploadRepository uploads;
    private final GuildIconStorage storage;
    private final GuildEventPublisher events;
    private final GuildIconPolicy policy;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public CommitGuildIconService(
            GuildAccess access,
            GuildRepository guilds,
            ChannelRepository channels,
            GuildIconUploadRepository uploads,
            GuildIconStorage storage,
            GuildEventPublisher events,
            GuildIconPolicy policy,
            Clock clock,
            TransactionTemplate transaction) {
        this.access = access;
        this.guilds = guilds;
        this.channels = channels;
        this.uploads = uploads;
        this.storage = storage;
        this.events = events;
        this.policy = policy;
        this.clock = clock;
        this.transaction = transaction;
    }

    @Override
    public Result handle(Command command) {
        UserId userId = UserId.of(command.userId());
        GuildId guildId = GuildId.of(command.guildId());
        ImageId imageId = ImageId.tryParse(command.imageId())
                .orElseThrow(() -> new GuildIconRejectedException(Reason.UPLOAD_NOT_FOUND));

        Guild guild = access.read(guildId, userId, Action.MANAGE_GUILD);
        if (imageId.equals(guild.icon())) {
            return result(guild, false);
        }
        GuildIconUpload upload = uploads.findPending(guildId, imageId)
                .orElseThrow(() -> new GuildIconRejectedException(Reason.UPLOAD_NOT_FOUND));
        Instant now = clock.instant();
        if (upload.isExpiredAt(now)) {
            throw new GuildIconRejectedException(Reason.UPLOAD_EXPIRED);
        }

        byte[] head = storage.readFirstBytes(guildId, imageId, policy.inspectBytes())
                .orElseThrow(() -> new GuildIconRejectedException(Reason.UPLOAD_INCOMPLETE));
        SniffedImage image = ImageSniffer.sniff(head).orElseThrow(() -> refuse(imageId, Reason.UNREADABLE_IMAGE));
        policy.checkContent(image).ifPresent(reason -> {
            throw refuse(imageId, reason);
        });

        return transaction.execute(status -> {
            Guild locked = access.lock(guildId, userId, Action.MANAGE_GUILD);
            if (imageId.equals(locked.icon())) { // a concurrent commit of the same ticket won
                return result(locked, false);
            }
            uploads.lockPending(guildId, imageId)
                    .orElseThrow(() -> new GuildIconRejectedException(Reason.UPLOAD_NOT_FOUND));
            uploads.markCurrent(imageId);
            uploads.discardPendingOf(guildId);
            if (locked.icon() != null) {
                uploads.retire(guildId, locked.icon(), now);
            }
            Guild updated = locked.withIcon(imageId);
            guilds.update(updated);
            events.publish(new GuildUpdated(updated, now));
            return result(updated, true);
        });
    }

    /** Records the refused file for deletion, then returns the refusal to throw. */
    private GuildIconRejectedException refuse(ImageId imageId, Reason reason) {
        uploads.discard(imageId);
        return new GuildIconRejectedException(reason);
    }

    private Result result(Guild guild, boolean applied) {
        return new Result(GuildViews.of(guild, channels.listByGuild(guild.id())), applied);
    }
}
