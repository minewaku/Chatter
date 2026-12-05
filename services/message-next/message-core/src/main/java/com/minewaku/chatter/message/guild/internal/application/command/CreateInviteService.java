package com.minewaku.chatter.message.guild.internal.application.command;

import com.minewaku.chatter.message.guild.api.command.CreateInviteUseCase;
import com.minewaku.chatter.message.guild.internal.application.GuildAccess;
import com.minewaku.chatter.message.guild.internal.application.GuildPermissions.Action;
import com.minewaku.chatter.message.guild.internal.application.GuildViews;
import com.minewaku.chatter.message.guild.internal.model.Guild;
import com.minewaku.chatter.message.guild.internal.model.Invite;
import com.minewaku.chatter.message.guild.internal.port.InviteCodeGenerator;
import com.minewaku.chatter.message.guild.internal.port.InviteRepository;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A code that is already taken is drawn again; a few clashes in a row mean something is wrong with the source. */
@Service
public class CreateInviteService implements CreateInviteUseCase {

    static final int ATTEMPTS = 5;

    private final GuildAccess access;
    private final InviteRepository invites;
    private final InviteCodeGenerator codes;
    private final Clock clock;

    public CreateInviteService(GuildAccess access, InviteRepository invites, InviteCodeGenerator codes, Clock clock) {
        this.access = access;
        this.invites = invites;
        this.codes = codes;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result handle(Command command) {
        if (command.maxUses() != null && (command.maxUses() < 1 || command.maxUses() > MAX_USES)) {
            throw new InvalidValueException("maxUses", "invite_max_uses", "Max uses must be 1 to 1000, or absent.");
        }
        Long expiresIn = command.expiresInSeconds();
        if (expiresIn != null && (expiresIn < MIN_EXPIRES_IN_SECONDS || expiresIn > MAX_EXPIRES_IN_SECONDS)) {
            throw new InvalidValueException(
                    "expiresInSeconds",
                    "invite_expires_in",
                    "An invite must expire in 60 seconds to 30 days, or never.");
        }
        UserId inviterId = UserId.of(command.userId());
        Guild guild = access.lock(GuildId.of(command.guildId()), inviterId, Action.MANAGE_INVITES);
        Instant now = clock.instant();
        Instant expiresAt = expiresIn == null ? null : now.plusSeconds(expiresIn);

        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            Invite invite = new Invite(codes.next(), guild.id(), inviterId, command.maxUses(), 0, expiresAt, now);
            if (invites.insert(invite)) {
                return new Result(GuildViews.of(invite));
            }
        }
        throw new IllegalStateException("no free invite code after " + ATTEMPTS + " attempts");
    }
}
