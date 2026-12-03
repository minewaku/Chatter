package com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2;

import com.minewaku.chatter.message.message.api.exception.AttachmentStorageUnavailableException;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

/**
 * The AWS SDK v2 implementation of {@link ObjectStoreClient}. Built for Cloudflare R2 and works against any S3-compatible endpoint. Checksums are
 * only calculated when an operation requires them: a presigned PUT cannot carry a checksum of a body that does not exist
 * yet, and several S3-compatible providers reject the optional ones.
 */
public class SdkObjectStoreClient implements ObjectStoreClient, AutoCloseable {

    private final S3Client s3;
    private final S3Presigner presigner;

    public SdkObjectStoreClient(
            String endpoint,
            String region,
            boolean pathStyle,
            String accessKey,
            String secretKey,
            Duration apiCallTimeout,
            Duration apiCallAttemptTimeout) {
        StaticCredentialsProvider credentials =
                StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey));
        S3Configuration serviceConfiguration =
                S3Configuration.builder().pathStyleAccessEnabled(pathStyle).build();

        var clientBuilder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(credentials)
                .serviceConfiguration(serviceConfiguration)
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .overrideConfiguration(o -> o.apiCallTimeout(apiCallTimeout).apiCallAttemptTimeout(apiCallAttemptTimeout));
        var presignerBuilder = S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(credentials)
                .serviceConfiguration(serviceConfiguration);
        if (!endpoint.isBlank()) {
            clientBuilder.endpointOverride(URI.create(endpoint));
            presignerBuilder.endpointOverride(URI.create(endpoint));
        }
        this.s3 = clientBuilder.build();
        this.presigner = presignerBuilder.build();
    }

    @Override
    public PresignedPut presignPut(String bucket, String key, String contentType, long contentLength, Duration validFor) {
        try {
            PutObjectRequest put = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .contentType(contentType)
                    .contentLength(contentLength)
                    .ifNoneMatch("*") // a ticket can create its object once; it cannot overwrite what was validated
                    .build();
            PresignedPutObjectRequest presigned =
                    presigner.presignPutObject(r -> r.signatureDuration(validFor).putObjectRequest(put));
            Map<String, String> headers = new LinkedHashMap<>();
            presigned.signedHeaders().forEach((name, values) -> {
                if (!name.equalsIgnoreCase("host")) {
                    headers.put(name, String.join(",", values));
                }
            });
            return new PresignedPut(presigned.url().toString(), headers);
        } catch (RuntimeException e) {
            throw map(e);
        }
    }

    @Override
    public Optional<RangeRead> readRange(String bucket, String key, long from, long toInclusive) {
        try {
            ResponseBytes<GetObjectResponse> read = s3.getObjectAsBytes(GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .range("bytes=" + from + "-" + toInclusive)
                    .build());
            byte[] bytes = read.asByteArray();
            return Optional.of(new RangeRead(bytes, totalLength(read.response(), bytes.length)));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            if (e.statusCode() == 416) {
                return Optional.of(new RangeRead(new byte[0], 0)); // the range starts past the end: the object is empty
            }
            throw map(e);
        } catch (RuntimeException e) {
            throw map(e);
        }
    }

    @Override
    public void delete(String bucket, String key) {
        try {
            s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
        } catch (NoSuchKeyException e) {
            // already gone: success
        } catch (RuntimeException e) {
            throw map(e);
        }
    }

    @Override
    public int deleteByPrefix(String bucket, String prefix) {
        try {
            int deleted = 0;
            String continuation = null;
            do {
                ListObjectsV2Response page = s3.listObjectsV2(ListObjectsV2Request.builder()
                        .bucket(bucket)
                        .prefix(prefix)
                        .continuationToken(continuation)
                        .build());
                List<ObjectIdentifier> keys = page.contents().stream()
                        .map(object -> ObjectIdentifier.builder().key(object.key()).build())
                        .toList();
                if (!keys.isEmpty()) {
                    DeleteObjectsResponse response = s3.deleteObjects(DeleteObjectsRequest.builder()
                            .bucket(bucket)
                            .delete(Delete.builder().objects(keys).quiet(true).build())
                            .build());
                    if (response.hasErrors() && !response.errors().isEmpty()) {
                        throw new AttachmentStorageUnavailableException(
                                "the storage refused to delete " + response.errors().size() + " objects");
                    }
                    deleted += keys.size();
                }
                continuation = Boolean.TRUE.equals(page.isTruncated()) ? page.nextContinuationToken() : null;
            } while (continuation != null);
            return deleted;
        } catch (AttachmentStorageUnavailableException e) {
            throw e;
        } catch (RuntimeException e) {
            throw map(e);
        }
    }

    /** The whole length from {@code Content-Range: bytes a-b/total}; the read length when the header is missing. */
    private static long totalLength(GetObjectResponse response, int readLength) {
        String range = response.contentRange();
        if (range != null) {
            int slash = range.lastIndexOf('/');
            if (slash >= 0 && slash < range.length() - 1 && !range.endsWith("*")) {
                try {
                    return Long.parseLong(range.substring(slash + 1).strip());
                } catch (NumberFormatException e) {
                    // fall through to the length that was read
                }
            }
        }
        Long length = response.contentLength();
        return length == null ? readLength : Math.max(length, readLength);
    }

    @Override
    public void close() {
        presigner.close();
        s3.close();
    }

    private static AttachmentStorageUnavailableException map(RuntimeException e) {
        if (e instanceof SdkException) {
            return new AttachmentStorageUnavailableException("the storage could not be reached or refused the call", e);
        }
        return new AttachmentStorageUnavailableException("the storage call failed", e);
    }
}
