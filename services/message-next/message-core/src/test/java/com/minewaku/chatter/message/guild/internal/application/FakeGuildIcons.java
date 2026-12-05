package com.minewaku.chatter.message.guild.internal.application;

import com.minewaku.chatter.message.guild.internal.model.GuildIconUpload;
import com.minewaku.chatter.message.guild.internal.port.GuildIconStorage;
import com.minewaku.chatter.message.guild.internal.port.GuildIconUploadRepository;
import com.minewaku.chatter.message.shared.exception.StorageUnavailableException;
import com.minewaku.chatter.message.shared.model.GuildId;
import com.minewaku.chatter.message.shared.model.ImageId;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The guild icon ledger and the bucket in memory. The ledger follows the SQL of {@code JdbcGuildIconUploadRepository},
 * including its {@code GREATEST} rules, so no write makes a row due before its ticket is closed.
 */
public class FakeGuildIcons implements GuildIconUploadRepository, GuildIconStorage {

    public final Map<ImageId, GuildIconUpload> rows = new LinkedHashMap<>();
    /** Stored files by image id: their bytes. */
    public final Map<ImageId, byte[]> files = new HashMap<>();
    public final List<ImageId> deletedFiles = new ArrayList<>();
    /** Image ids whose storage delete fails. */
    public final Set<ImageId> failingDeletes = new HashSet<>();
    public final List<Integer> readLimits = new ArrayList<>();

    @Override
    public void insert(GuildIconUpload upload) {
        if (rows.putIfAbsent(upload.imageId(), upload) != null) {
            throw new IllegalStateException("duplicate image id " + upload.imageId());
        }
    }

    @Override
    public Optional<GuildIconUpload> findPending(GuildId guildId, ImageId imageId) {
        return Optional.ofNullable(rows.get(imageId))
                .filter(row -> row.guildId().equals(guildId) && row.isPending());
    }

    @Override
    public Optional<GuildIconUpload> lockPending(GuildId guildId, ImageId imageId) {
        return findPending(guildId, imageId);
    }

    @Override
    public void markCurrent(ImageId imageId) {
        rows.computeIfPresent(imageId, (id, row) -> new GuildIconUpload(
                id, row.guildId(), null, row.ticketClosedAt(), latest(row.deleteAfter(), row.ticketClosedAt())));
    }

    @Override
    public void discard(ImageId imageId) {
        rows.computeIfPresent(imageId, (id, row) -> notPending(row));
    }

    @Override
    public void discardPendingOf(GuildId guildId) {
        rows.replaceAll((id, row) -> row.guildId().equals(guildId) && row.isPending() ? notPending(row) : row);
    }

    @Override
    public void retire(GuildId guildId, ImageId imageId, Instant now) {
        GuildIconUpload row = rows.get(imageId);
        if (row == null) {
            rows.put(imageId, new GuildIconUpload(imageId, guildId, null, null, now));
        } else {
            rows.put(imageId, new GuildIconUpload(
                    imageId, row.guildId(), null, row.ticketClosedAt(), latest(now, row.ticketClosedAt())));
        }
    }

    @Override
    public Optional<GuildIconUpload> lockNextDue(Instant now) {
        return rows.values().stream()
                .filter(row -> !row.deleteAfter().isAfter(now))
                .min(Comparator.comparing(GuildIconUpload::deleteAfter));
    }

    @Override
    public void postpone(ImageId imageId, Instant deleteAfter) {
        rows.computeIfPresent(imageId, (id, row) -> new GuildIconUpload(
                id, row.guildId(), row.expiresAt(), row.ticketClosedAt(), latest(deleteAfter, row.ticketClosedAt())));
    }

    @Override
    public void delete(ImageId imageId) {
        rows.remove(imageId);
    }

    @Override
    public IconUploadTicket issueUpload(
            GuildId guildId, ImageId imageId, String contentType, long size, Duration validFor) {
        return new IconUploadTicket(
                "https://bucket.test/guilds/" + guildId.value() + "/icon/" + imageId.value(),
                "PUT",
                Map.of("Content-Type", contentType, "Content-Length", Long.toString(size)),
                Map.of(),
                Instant.EPOCH.plus(validFor));
    }

    @Override
    public Optional<byte[]> readFirstBytes(GuildId guildId, ImageId imageId, int maxBytes) {
        readLimits.add(maxBytes);
        return Optional.ofNullable(files.get(imageId));
    }

    @Override
    public void delete(GuildId guildId, ImageId imageId) {
        if (failingDeletes.contains(imageId)) {
            throw new StorageUnavailableException("storage down");
        }
        files.remove(imageId);
        deletedFiles.add(imageId);
    }

    /** The first bytes of a PNG of this size: the signature and the IHDR chunk header. */
    public static byte[] png(int width, int height) {
        byte[] b = new byte[24];
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(signature, 0, b, 0, 8);
        b[11] = 13;
        b[12] = 'I';
        b[13] = 'H';
        b[14] = 'D';
        b[15] = 'R';
        putInt(b, 16, width);
        putInt(b, 20, height);
        return b;
    }

    /** The first bytes of a GIF of this size. */
    public static byte[] gif(int width, int height) {
        byte[] b = {'G', 'I', 'F', '8', '9', 'a', 0, 0, 0, 0};
        b[6] = (byte) width;
        b[7] = (byte) (width >> 8);
        b[8] = (byte) height;
        b[9] = (byte) (height >> 8);
        return b;
    }

    private static void putInt(byte[] b, int offset, int value) {
        b[offset] = (byte) (value >>> 24);
        b[offset + 1] = (byte) (value >>> 16);
        b[offset + 2] = (byte) (value >>> 8);
        b[offset + 3] = (byte) value;
    }

    private static GuildIconUpload notPending(GuildIconUpload row) {
        return new GuildIconUpload(row.imageId(), row.guildId(), null, row.ticketClosedAt(), row.deleteAfter());
    }

    private static Instant latest(Instant value, Instant floor) {
        return floor == null || value.isAfter(floor) ? value : floor;
    }
}
