package com.minewaku.chatter.profile.profile.internal.application.fakes;

import com.minewaku.chatter.profile.profile.internal.model.ImageId;
import com.minewaku.chatter.profile.profile.internal.model.ImageSlot;
import com.minewaku.chatter.profile.profile.internal.model.OwnedImage;
import com.minewaku.chatter.profile.profile.internal.model.PendingUpload;
import com.minewaku.chatter.profile.profile.internal.model.UserId;
import com.minewaku.chatter.profile.profile.internal.port.repository.PendingUploadRepository;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** The upload ledger in memory, with the same rules as the SQL adapter. */
public class FakePendingUploads implements PendingUploadRepository {

    public final Map<ImageId, PendingUpload> rows = new LinkedHashMap<>();

    @Override
    public Optional<PendingUpload> findPending(UserId userId, ImageId imageId) {
        return Optional.ofNullable(rows.get(imageId))
                .filter(PendingUpload::isPending)
                .filter(u -> u.image().userId().equals(userId));
    }

    @Override
    public Optional<PendingUpload> lockPending(UserId userId, ImageId imageId) {
        return findPending(userId, imageId);
    }

    @Override
    public void insert(PendingUpload upload) {
        rows.put(upload.image().imageId(), upload);
    }

    @Override
    public void markCurrent(ImageId imageId) {
        rows.computeIfPresent(imageId, (id, upload) -> ended(upload));
    }

    @Override
    public void discard(ImageId imageId) {
        rows.computeIfPresent(imageId, (id, upload) -> ended(upload));
    }

    @Override
    public void retire(OwnedImage image, Instant now) {
        PendingUpload row = rows.get(image.imageId());
        Instant closed = row == null ? null : row.ticketClosedAt();
        rows.put(image.imageId(), new PendingUpload(image, null, closed, notBefore(closed, now)));
    }

    private static PendingUpload ended(PendingUpload upload) {
        return new PendingUpload(upload.image(), null, upload.ticketClosedAt(), upload.deleteAfter());
    }

    private static Instant notBefore(Instant closed, Instant time) {
        return closed != null && closed.isAfter(time) ? closed : time;
    }

    @Override
    public void discardAllPending(UserId userId) {
        for (PendingUpload upload : java.util.List.copyOf(rows.values())) {
            if (upload.isPending() && upload.image().userId().equals(userId)) {
                rows.put(upload.image().imageId(), ended(upload));
            }
        }
    }

    @Override
    public void discardPending(UserId userId, ImageSlot slot) {
        for (PendingUpload upload : java.util.List.copyOf(rows.values())) {
            if (upload.isPending() && upload.image().userId().equals(userId) && upload.image().slot() == slot) {
                rows.put(upload.image().imageId(), ended(upload));
            }
        }
    }

    @Override
    public void delete(ImageId imageId) {
        rows.remove(imageId);
    }

    @Override
    public Optional<PendingUpload> lockNextDue(Instant now) {
        return rows.values().stream()
                .filter(u -> u.isDueAt(now))
                .min(Comparator.comparing(PendingUpload::deleteAfter));
    }

    @Override
    public void postpone(ImageId imageId, Instant deleteAfter) {
        PendingUpload row = rows.get(imageId);
        rows.put(imageId, new PendingUpload(row.image(), row.expiresAt(), row.ticketClosedAt(), notBefore(row.ticketClosedAt(), deleteAfter)));
    }
}
