package com.minewaku.chatter.message.shared.image;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** Headers only: the format and dimensions of the four formats, and "not an image" for anything else. */
class ImageSnifferTest {

    static byte[] png(int width, int height) {
        Bytes b = new Bytes().raw(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A).raw(0, 0, 0, 13).text("IHDR");
        return b.bigEndian(width).bigEndian(height).raw(8, 6, 0, 0, 0).bytes();
    }

    static byte[] jpeg(int width, int height) {
        return new Bytes()
                .raw(0xFF, 0xD8)
                .raw(0xFF, 0xE0, 0x00, 0x10).text("JFIF").raw(0, 1, 1, 0, 0, 1, 0, 1, 0, 0) // APP0, 16 bytes
                .raw(0xFF, 0xFF) // a fill byte before the next marker
                .raw(0xFF, 0xC0, 0x00, 0x11, 0x08)
                .raw(height >> 8, height & 0xFF, width >> 8, width & 0xFF)
                .raw(3, 1, 0x22, 0, 2, 0x11, 1, 3, 0x11, 1)
                .bytes();
    }

    @Test
    void readsPng() {
        assertThat(ImageSniffer.sniff(png(640, 480))).contains(new SniffedImage("png", "image/png", 640, 480));
    }

    @Test
    void readsJpegPastOtherSegments() {
        assertThat(ImageSniffer.sniff(jpeg(1920, 1080)))
                .contains(new SniffedImage("jpg", "image/jpeg", 1920, 1080));
    }

    @Test
    void aJpegWhoseScanComesBeforeAnyFrameIsNotAnImage() {
        byte[] scanFirst = new Bytes().raw(0xFF, 0xD8, 0xFF, 0xDA, 0x00, 0x08, 0, 0, 0, 0, 0, 0).bytes();

        assertThat(ImageSniffer.sniff(scanFirst)).isEmpty();
    }

    @Test
    void readsGif() {
        byte[] gif = new Bytes().text("GIF89a").raw(0x20, 0x03, 0x58, 0x02).raw(0, 0, 0).bytes();

        assertThat(ImageSniffer.sniff(gif)).contains(new SniffedImage("gif", "image/gif", 800, 600));
    }

    @Test
    void readsTheThreeKindsOfWebp() {
        byte[] lossy = webp("VP8 ").raw(0, 0, 0).raw(0x9D, 0x01, 0x2A).raw(0x40, 0x01, 0xF0, 0x00).bytes();
        // VP8L: width-1 in the low 14 bits, height-1 in the next 14
        long bits = (99L) | (49L << 14);
        byte[] lossless = webp("VP8L")
                .raw(0x2F)
                .raw((int) (bits & 0xFF), (int) ((bits >> 8) & 0xFF), (int) ((bits >> 16) & 0xFF), (int) (bits >> 24))
                .raw(0, 0, 0, 0, 0)
                .bytes();
        byte[] extended = webp("VP8X").raw(0, 0, 0, 0).raw(0xFF, 0x0F, 0x00).raw(0x37, 0x04, 0x00).bytes();

        assertThat(ImageSniffer.sniff(lossy)).contains(new SniffedImage("webp", "image/webp", 320, 240));
        assertThat(ImageSniffer.sniff(lossless)).contains(new SniffedImage("webp", "image/webp", 100, 50));
        assertThat(ImageSniffer.sniff(extended)).contains(new SniffedImage("webp", "image/webp", 4096, 1080));
    }

    @Test
    void anythingElseIsNotAnImage() {
        assertThat(ImageSniffer.sniff(null)).isEmpty();
        assertThat(ImageSniffer.sniff(new byte[0])).isEmpty();
        assertThat(ImageSniffer.sniff("%PDF-1.7 hello".getBytes(StandardCharsets.US_ASCII))).isEmpty();
        assertThat(ImageSniffer.sniff(png(0, 480))).isEmpty(); // no usable dimensions
    }

    @Test
    void aHeaderCutShortIsNotAnImage() {
        assertThat(ImageSniffer.sniff(Arrays.copyOf(png(640, 480), 20))).isEmpty();
        assertThat(ImageSniffer.sniff(Arrays.copyOf(jpeg(640, 480), 26))).isEmpty();
        assertThat(ImageSniffer.sniff(Arrays.copyOf(webp("VP8X").bytes(), 24))).isEmpty();
    }

    private static Bytes webp(String chunk) {
        return new Bytes().text("RIFF").raw(0, 0, 0, 0).text("WEBP").text(chunk).raw(0x10, 0, 0, 0);
    }

    /** A small builder for header bytes. */
    static final class Bytes {

        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        Bytes raw(int... values) {
            for (int value : values) {
                out.write(value);
            }
            return this;
        }

        Bytes text(String ascii) {
            out.writeBytes(ascii.getBytes(StandardCharsets.US_ASCII));
            return this;
        }

        Bytes bigEndian(int value) {
            return raw(value >>> 24, (value >>> 16) & 0xFF, (value >>> 8) & 0xFF, value & 0xFF);
        }

        byte[] bytes() {
            return out.toByteArray();
        }
    }
}
