package com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * The only place that knows buckets and keys, and the seam between the storage adapter and the SDK. Every provider or
 * connection failure surfaces as {@code AttachmentStorageUnavailableException}; an SDK exception never crosses this
 * interface.
 */
public interface ObjectStoreClient {

    /**
     * Signs a PUT for one object, fixing its content type and length and allowing it to create the object only, never
     * to overwrite one. Makes no network call.
     */
    PresignedPut presignPut(String bucket, String key, String contentType, long contentLength, Duration validFor);

    /**
     * Bytes {@code from} to {@code toInclusive} of an object (fewer when the object ends sooner) and the object's whole
     * length, or empty when the object does not exist. An object that exists but has no bytes gives an empty array and
     * a length of 0.
     */
    Optional<RangeRead> readRange(String bucket, String key, long from, long toInclusive);

    /** Deletes an object. A missing object counts as success. */
    void delete(String bucket, String key);

    /** Deletes every object whose key starts with {@code prefix}, page by page. Returns how many were deleted. */
    int deleteByPrefix(String bucket, String prefix);

    /** A signed address and the headers the client has to send with it (without {@code Host}). */
    record PresignedPut(String url, Map<String, String> signedHeaders) {}

    /** Part of an object's content, and the object's whole length. */
    record RangeRead(byte[] bytes, long totalLength) {}
}
