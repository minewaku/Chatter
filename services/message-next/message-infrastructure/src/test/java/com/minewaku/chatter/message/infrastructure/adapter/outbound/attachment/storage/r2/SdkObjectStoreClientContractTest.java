package com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2.ObjectStoreClient.PresignedPut;
import com.minewaku.chatter.message.infrastructure.adapter.outbound.attachment.storage.r2.ObjectStoreClient.RangeRead;
import com.minewaku.chatter.message.infrastructure.support.S3EmulatorContainer;
import com.minewaku.chatter.message.shared.exception.StorageUnavailableException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * Proves, against a real S3-compatible server, what the attachment adapter assumes about the SDK: a signed PUT is
 * accepted, a ranged read also gives the whole length, an empty or missing object, and delete by prefix. Skipped (and
 * says so) when the emulator cannot be started, for example without Docker.
 */
class SdkObjectStoreClientContractTest {

    private static final String BUCKET = "media-" + UUID.randomUUID().toString().substring(0, 8);
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private static S3EmulatorContainer emulator;
    private static SdkObjectStoreClient client;
    private static S3Client admin;

    @BeforeAll
    static void start() {
        try {
            emulator = new S3EmulatorContainer();
            emulator.start();
        } catch (RuntimeException e) {
            System.out.println("SKIPPED SdkObjectStoreClientContractTest: S3 emulator unavailable: " + e.getMessage());
            emulator = null;
        }
        assumeTrue(emulator != null, "S3 emulator unavailable");
        admin = S3Client.builder()
                .endpointOverride(URI.create(emulator.endpoint()))
                .region(Region.US_EAST_1)
                .forcePathStyle(true)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(S3EmulatorContainer.ACCESS_KEY, S3EmulatorContainer.SECRET_KEY)))
                .build();
        admin.createBucket(CreateBucketRequest.builder().bucket(BUCKET).build());
        client = new SdkObjectStoreClient(
                emulator.endpoint(),
                "us-east-1",
                true,
                S3EmulatorContainer.ACCESS_KEY,
                S3EmulatorContainer.SECRET_KEY,
                Duration.ofSeconds(10),
                Duration.ofSeconds(5));
    }

    @AfterAll
    static void stop() {
        if (client != null) {
            client.close();
        }
        if (admin != null) {
            admin.close();
        }
        if (emulator != null) {
            emulator.stop();
        }
    }

    @Test
    void aSignedPutIsAcceptedAndARangedReadGivesTheWholeLength() throws Exception {
        byte[] body = "0123456789abcdefghij".getBytes(StandardCharsets.US_ASCII);
        String key = "messages/200/" + UUID.randomUUID();

        assertThat(put(client.presignPut(BUCKET, key, "text/plain", body.length, Duration.ofMinutes(5)), body))
                .isEqualTo(200);

        RangeRead read = client.readRange(BUCKET, key, 0, 9).orElseThrow();
        assertThat(read.bytes()).isEqualTo("0123456789".getBytes(StandardCharsets.US_ASCII));
        assertThat(read.totalLength()).isEqualTo(20);
    }

    @Test
    void aRangeBeyondTheEndGivesWhatThereIs() {
        String key = "messages/200/" + UUID.randomUUID();
        store(key, "short");

        RangeRead read = client.readRange(BUCKET, key, 0, 65_535).orElseThrow();
        assertThat(read.bytes()).isEqualTo("short".getBytes(StandardCharsets.US_ASCII));
        assertThat(read.totalLength()).isEqualTo(5);
    }

    @Test
    void anEmptyObjectIsThereWithNoBytes() {
        String key = "messages/200/" + UUID.randomUUID();
        store(key, "");

        RangeRead read = client.readRange(BUCKET, key, 0, 9).orElseThrow();
        assertThat(read.bytes()).isEmpty();
        assertThat(read.totalLength()).isZero();
    }

    @Test
    void aMissingObjectIsEmptyAndDeletingItSucceeds() {
        assertThat(client.readRange(BUCKET, "messages/200/missing", 0, 9)).isEmpty();
        client.delete(BUCKET, "messages/200/missing");
    }

    @Test
    void deletingAPrefixRemovesOnlyItsObjects() {
        String channel = "messages/" + UUID.randomUUID().getMostSignificantBits() + "/";
        store(channel + "a", "a");
        store(channel + "b", "b");
        String neighbour = channel.substring(0, channel.length() - 1) + "9/a"; // same start, another channel
        store(neighbour, "n");

        assertThat(client.deleteByPrefix(BUCKET, channel)).isEqualTo(2);
        assertThat(client.readRange(BUCKET, channel + "a", 0, 0)).isEmpty();
        assertThat(client.readRange(BUCKET, neighbour, 0, 0)).isPresent();
        assertThat(client.deleteByPrefix(BUCKET, channel)).isZero(); // safe to repeat
    }

    @Test
    void aMissingBucketIsUnavailableNotAnSdkException() {
        assertThatThrownBy(() -> client.deleteByPrefix("no-such-bucket-" + UUID.randomUUID(), "messages/1/"))
                .isInstanceOf(StorageUnavailableException.class);
    }

    private static void store(String key, String content) {
        admin.putObject(PutObjectRequest.builder().bucket(BUCKET).key(key).build(), RequestBody.fromString(content));
    }

    private static int put(PresignedPut presigned, byte[] body) throws Exception {
        HttpRequest.Builder request =
                HttpRequest.newBuilder(URI.create(presigned.url())).PUT(HttpRequest.BodyPublishers.ofByteArray(body));
        presigned.signedHeaders().forEach((name, value) -> {
            if (!name.equalsIgnoreCase("content-length")) { // the JDK client sets it from the body
                request.header(name, value);
            }
        });
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
