package com.minewaku.chatter.message.guild.internal.model;

import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * A change of a guild that realtime delivery must learn about (spec 015 research R16, R17). Each one is written to the
 * outbox in the transaction of the change, so a committed change is always announced and a rolled-back one never is.
 * All events of one guild share its id as key and therefore keep their order.
 */
public sealed interface GuildEvent {

    GuildId guildId();

    Instant occurredAt();

    /** The name on the wire, in the {@code eventType} header. */
    default String type() {
        return getClass().getSimpleName();
    }

    /** A guild was created; the owner is its only member and {@code channels} its first channels. */
    record GuildCreated(Guild guild, List<Channel> channels, Instant occurredAt) implements GuildEvent {
        public GuildCreated {
            Objects.requireNonNull(guild, "guild must not be null");
            channels = List.copyOf(channels);
            Objects.requireNonNull(occurredAt, "occurred at must not be null");
        }

        @Override
        public GuildId guildId() {
            return guild.id();
        }
    }

    /** Name, description or icon changed; {@code guild} is the state after the change. */
    record GuildUpdated(Guild guild, Instant occurredAt) implements GuildEvent {
        public GuildUpdated {
            Objects.requireNonNull(guild, "guild must not be null");
            Objects.requireNonNull(occurredAt, "occurred at must not be null");
        }

        @Override
        public GuildId guildId() {
            return guild.id();
        }
    }

    /** The guild and everything in it is gone. */
    record GuildDeleted(GuildId guildId, Instant occurredAt) implements GuildEvent {
        public GuildDeleted {
            Objects.requireNonNull(guildId, "guild id must not be null");
            Objects.requireNonNull(occurredAt, "occurred at must not be null");
        }
    }

    record ChannelCreated(Channel channel, Instant occurredAt) implements GuildEvent {
        public ChannelCreated {
            Objects.requireNonNull(channel, "channel must not be null");
            Objects.requireNonNull(occurredAt, "occurred at must not be null");
        }

        @Override
        public GuildId guildId() {
            return channel.guildId();
        }
    }

    /** {@code channel} is the state after the change. */
    record ChannelUpdated(Channel channel, Instant occurredAt) implements GuildEvent {
        public ChannelUpdated {
            Objects.requireNonNull(channel, "channel must not be null");
            Objects.requireNonNull(occurredAt, "occurred at must not be null");
        }

        @Override
        public GuildId guildId() {
            return channel.guildId();
        }
    }

    record ChannelDeleted(GuildId guildId, ChannelId channelId, Instant occurredAt) implements GuildEvent {
        public ChannelDeleted {
            Objects.requireNonNull(guildId, "guild id must not be null");
            Objects.requireNonNull(channelId, "channel id must not be null");
            Objects.requireNonNull(occurredAt, "occurred at must not be null");
        }
    }

    record MemberAdded(Member member, Instant occurredAt) implements GuildEvent {
        public MemberAdded {
            Objects.requireNonNull(member, "member must not be null");
            Objects.requireNonNull(occurredAt, "occurred at must not be null");
        }

        @Override
        public GuildId guildId() {
            return member.guildId();
        }
    }

    /** Why a member is no longer one. */
    enum RemovalReason {
        LEFT,
        KICKED,
        BANNED
    }

    record MemberRemoved(GuildId guildId, UserId userId, RemovalReason reason, Instant occurredAt)
            implements GuildEvent {
        public MemberRemoved {
            Objects.requireNonNull(guildId, "guild id must not be null");
            Objects.requireNonNull(userId, "user id must not be null");
            Objects.requireNonNull(reason, "reason must not be null");
            Objects.requireNonNull(occurredAt, "occurred at must not be null");
        }
    }

    /**
     * {@code guild} is the state after the change, so realtime announces it as any other guild update; its owner is the
     * new one.
     */
    record OwnershipTransferred(Guild guild, UserId previousOwnerId, Instant occurredAt) implements GuildEvent {
        public OwnershipTransferred {
            Objects.requireNonNull(guild, "guild must not be null");
            Objects.requireNonNull(previousOwnerId, "previous owner id must not be null");
            Objects.requireNonNull(occurredAt, "occurred at must not be null");
        }

        @Override
        public GuildId guildId() {
            return guild.id();
        }

        public UserId newOwnerId() {
            return guild.ownerId();
        }
    }
}
