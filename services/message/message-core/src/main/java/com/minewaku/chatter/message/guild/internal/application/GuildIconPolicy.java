package com.minewaku.chatter.message.guild.internal.application;

import com.minewaku.chatter.message.guild.api.exception.GuildIconRejectedException.Reason;
import com.minewaku.chatter.message.shared.image.SniffedImage;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * What a guild icon may be and how its tickets and sweep behave (research R18; the values of profile's avatar). The
 * request check judges what the client declares, the content check what the stored file's own bytes say.
 *
 * @param allowedFormats short names ({@code jpg}, {@code png}, {@code webp}), as {@code ImageSniffer} names them
 * @param inspectBytes how many first bytes of the stored file are read at commit
 */
public record GuildIconPolicy(
        long maxBytes,
        int maxDimension,
        Set<String> allowedFormats,
        Duration ticketLifetime,
        Duration grace,
        int inspectBytes,
        int sweepBatchSize,
        Duration sweepRetryDelay) {

    public GuildIconPolicy {
        allowedFormats = Set.copyOf(allowedFormats);
    }

    public static Optional<String> formatOf(String contentType) {
        if (contentType == null) {
            return Optional.empty();
        }
        return switch (contentType.strip().toLowerCase(Locale.ROOT)) {
            case "image/jpeg" -> Optional.of("jpg");
            case "image/png" -> Optional.of("png");
            case "image/webp" -> Optional.of("webp");
            case "image/gif" -> Optional.of("gif");
            default -> Optional.empty();
        };
    }

    public Optional<Reason> checkRequest(String contentType, long size) {
        if (formatOf(contentType).filter(allowedFormats::contains).isEmpty()) {
            return Optional.of(Reason.FORMAT_NOT_ALLOWED);
        }
        if (size <= 0 || size > maxBytes) {
            return Optional.of(Reason.FILE_TOO_LARGE);
        }
        return Optional.empty();
    }

    public Optional<Reason> checkContent(SniffedImage image) {
        if (!allowedFormats.contains(image.format())) {
            return Optional.of(Reason.FORMAT_NOT_ALLOWED);
        }
        if (image.width() > maxDimension || image.height() > maxDimension) {
            return Optional.of(Reason.DIMENSIONS_NOT_ALLOWED);
        }
        return Optional.empty();
    }
}
