package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.ProcessedImage;
import com.DM.CRM.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Picture rules: real type from the first bytes, size limit, thumbnail, resize, hash. No database needed. */
class ImageServiceImplTest {

    private final ImageServiceImpl service = new ImageServiceImpl(5 * 1024 * 1024, 4096);

    private static byte[] picture(int width, int height, String format) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                image.setRGB(x, y, (x * 7 + y * 13) & 0xFFFFFF);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);
        return out.toByteArray();
    }

    private static MockMultipartFile upload(String name, byte[] bytes) {
        return new MockMultipartFile("files", name, "application/octet-stream", bytes);
    }

    @Test
    void smallPngIsAcceptedAndHasNoThumbnail() throws IOException {
        ProcessedImage image = service.process(upload("logo.png", picture(100, 50, "png")));

        assertThat(image.extension()).isEqualTo("png");
        assertThat(image.contentType()).isEqualTo("image/png");
        assertThat(image.width()).isEqualTo(100);
        assertThat(image.height()).isEqualTo(50);
        assertThat(image.thumbnail()).isNull();
    }

    @Test
    void bigPngGetsAThumbnailOfAtMost320() throws IOException {
        ProcessedImage image = service.process(upload("big.png", picture(1000, 600, "png")));

        assertThat(image.thumbnail()).isNotNull();
        assertThat(image.thumbContentType()).isEqualTo("image/png");
        BufferedImage thumb = ImageIO.read(new ByteArrayInputStream(image.thumbnail()));
        assertThat(Math.max(thumb.getWidth(), thumb.getHeight())).isLessThanOrEqualTo(320);
    }

    @Test
    void bigJpegKeepsItsFormatInTheThumbnail() throws IOException {
        ProcessedImage image = service.process(upload("photo.jpg", picture(800, 800, "jpg")));

        assertThat(image.extension()).isEqualTo("jpg");
        assertThat(image.thumbContentType()).isEqualTo("image/jpeg");
    }

    @Test
    void gifIsAccepted() throws IOException {
        assertThat(service.process(upload("a.gif", picture(40, 40, "gif"))).extension()).isEqualTo("gif");
    }

    @Test
    void textFileRenamedToPngIsRefused() {
        assertThatThrownBy(() -> service.process(upload("evil.png", "just some text, not a picture".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("not a PNG, JPEG, WEBP or GIF");
    }

    @Test
    void svgIsRefused() {
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> service.process(upload("logo.svg", svg))).isInstanceOf(ValidationException.class);
    }

    @Test
    void emptyFileIsRefused() {
        assertThatThrownBy(() -> service.process(upload("x.png", new byte[0]))).isInstanceOf(ValidationException.class);
    }

    @Test
    void oversizeFileIsRefusedBeforeItIsRead() throws IOException {
        ImageServiceImpl small = new ImageServiceImpl(1000, 4096);
        byte[] big = picture(300, 300, "png");
        assertThat(big.length).isGreaterThan(1000);

        assertThatThrownBy(() -> small.process(upload("big.png", big)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("too large");
    }

    @Test
    void veryLargePictureIsShrunkToTheMaximumSide() throws IOException {
        ImageServiceImpl strict = new ImageServiceImpl(5 * 1024 * 1024, 200);
        ProcessedImage image = strict.process(upload("huge.png", picture(400, 300, "png")));

        assertThat(Math.max(image.width(), image.height())).isLessThanOrEqualTo(200);
        assertThat(image.sizeBytes()).isEqualTo(image.data().length);
    }

    @Test
    void hashIsTheSha256OfTheStoredBytes() throws Exception {
        ProcessedImage image = service.process(upload("a.png", picture(60, 60, "png")));

        String expected = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(image.data()));
        assertThat(image.sha256()).isEqualTo(expected);
    }

    @Test
    void webpIsAcceptedWithItsSizeFromTheHeaderAndNoThumbnail() {
        byte[] webp = new byte[40];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, webp, 0, 4);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, webp, 8, 4);
        System.arraycopy("VP8X".getBytes(StandardCharsets.US_ASCII), 0, webp, 12, 4);
        webp[24] = (byte) (640 - 1);            // width - 1, 24 bits little endian
        webp[25] = (byte) ((640 - 1) >> 8);
        webp[27] = (byte) (480 - 1);            // height - 1
        webp[28] = (byte) ((480 - 1) >> 8);

        ProcessedImage image = service.process(upload("a.webp", webp));

        assertThat(image.extension()).isEqualTo("webp");
        assertThat(image.width()).isEqualTo(640);
        assertThat(image.height()).isEqualTo(480);
        assertThat(image.thumbnail()).isNull();
    }
}
