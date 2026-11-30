package at.findme.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class ImageSanitizerTest {

    private static byte[] image(String format, int w, int h, int type) throws Exception {
        BufferedImage img = new BufferedImage(w, h, type);
        for (int x = 0; x < w; x++) {
            img.setRGB(x, x % h, 0xFF336699);
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, format, bos);
        return bos.toByteArray();
    }

    /** Fügt einen APP1/EXIF-Abschnitt mit erkennbarem Inhalt hinter SOI ein. */
    private static byte[] withExif(byte[] jpeg) {
        byte[] payload = "Exif\0\0GPS-LATITUDE-47.26".getBytes(StandardCharsets.ISO_8859_1);
        int len = payload.length + 2;
        byte[] out = new byte[jpeg.length + 4 + payload.length];
        out[0] = jpeg[0];
        out[1] = jpeg[1];
        out[2] = (byte) 0xFF;
        out[3] = (byte) 0xE1;
        out[4] = (byte) (len >> 8);
        out[5] = (byte) len;
        System.arraycopy(payload, 0, out, 6, payload.length);
        System.arraycopy(jpeg, 2, out, 6 + payload.length, jpeg.length - 2);
        return out;
    }

    @Test
    void jpegMetadataIsRemoved() throws Exception {
        byte[] source = withExif(image("jpeg", 64, 48, BufferedImage.TYPE_INT_RGB));
        assertTrue(new String(source, StandardCharsets.ISO_8859_1).contains("GPS-LATITUDE"));
        ImageSanitizer.SanitizedImage result = ImageSanitizer.sanitize(source, 5_000_000);
        assertEquals("image/jpeg", result.contentType());
        assertEquals(64, result.width());
        assertFalse(new String(result.data(), StandardCharsets.ISO_8859_1).contains("GPS-LATITUDE"));
        assertEquals(64, result.sha256().length());
    }

    @Test
    void largeImagesAreScaled() throws Exception {
        byte[] source = image("png", 4000, 1000, BufferedImage.TYPE_INT_RGB);
        ImageSanitizer.SanitizedImage result = ImageSanitizer.sanitize(source, 50_000_000);
        assertEquals(ImageSanitizer.MAX_EDGE, result.width());
        assertEquals(512, result.height());
        assertEquals("image/jpeg", result.contentType(), "PNG ohne Transparenz wird als JPEG gespeichert");
    }

    @Test
    void transparentPngStaysPng() throws Exception {
        byte[] source = image("png", 20, 20, BufferedImage.TYPE_INT_ARGB);
        assertEquals("image/png", ImageSanitizer.sanitize(source, 5_000_000).contentType());
    }

    @Test
    void rejectsSpoofedAndOversizedFiles() throws Exception {
        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        assertThrows(ImageSanitizer.InvalidImageException.class, () -> ImageSanitizer.sanitize(html, 5_000_000));
        byte[] fakeJpeg = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3};
        assertThrows(ImageSanitizer.InvalidImageException.class, () -> ImageSanitizer.sanitize(fakeJpeg, 5_000_000));
        byte[] ok = image("jpeg", 10, 10, BufferedImage.TYPE_INT_RGB);
        assertThrows(ImageSanitizer.InvalidImageException.class, () -> ImageSanitizer.sanitize(ok, 10));
        assertThrows(ImageSanitizer.InvalidImageException.class, () -> ImageSanitizer.sanitize(new byte[0], 10));
    }
}
