package at.findme.storage;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HexFormat;
import java.util.Iterator;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

import at.findme.common.crypto.Tokens;

/**
 * Prüft hochgeladene Bilder (SEC13) und entfernt sämtliche Metadaten wie EXIF/GPS (SEC14),
 * indem das Bild dekodiert und neu kodiert wird. Akzeptiert werden ausschließlich JPEG und PNG,
 * erkannt anhand der Dateisignatur – nicht anhand des vom Client gemeldeten Typs.
 */
public final class ImageSanitizer {

    public static final int MAX_SOURCE_PIXELS = 40_000_000;
    public static final int MAX_EDGE = 2048;

    /** Ergebnis der Bereinigung. */
    public record SanitizedImage(byte[] data, String contentType, int width, int height, String sha256) {
    }

    /** Ungültige oder nicht unterstützte Datei. */
    public static class InvalidImageException extends Exception {
        public InvalidImageException(String message) {
            super(message);
        }
    }

    private ImageSanitizer() {
    }

    static String detectType(byte[] data) {
        if (data.length >= 3 && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (data.length >= 8 && (data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G'
                && data[4] == 0x0D && data[5] == 0x0A && data[6] == 0x1A && data[7] == 0x0A) {
            return "image/png";
        }
        return null;
    }

    public static SanitizedImage sanitize(byte[] data, long maxBytes) throws InvalidImageException {
        if (data == null || data.length == 0) {
            throw new InvalidImageException("Leere Datei");
        }
        if (data.length > maxBytes) {
            throw new InvalidImageException("Datei ist zu groß");
        }
        String type = detectType(data);
        if (type == null) {
            throw new InvalidImageException("Nur JPEG- und PNG-Bilder sind erlaubt");
        }
        BufferedImage source = decodeSafely(data);
        BufferedImage scaled = scaleDown(source, type.equals("image/png") && source.getColorModel().hasAlpha());
        boolean keepPng = type.equals("image/png") && scaled.getColorModel().hasAlpha();
        byte[] out;
        try {
            out = keepPng ? writePng(scaled) : writeJpeg(toRgb(scaled), 0.85f);
        } catch (IOException e) {
            throw new InvalidImageException("Bild konnte nicht verarbeitet werden");
        }
        return new SanitizedImage(out, keepPng ? "image/png" : "image/jpeg", scaled.getWidth(), scaled.getHeight(),
                HexFormat.of().formatHex(Tokens.sha256(out)));
    }

    /** Liest zuerst nur die Abmessungen, um Dekompressionsbomben abzuwehren. */
    private static BufferedImage decodeSafely(byte[] data) throws InvalidImageException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new InvalidImageException("Bildformat nicht lesbar");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                long w = reader.getWidth(0);
                long h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || w * h > MAX_SOURCE_PIXELS) {
                    throw new InvalidImageException("Bildabmessungen unzulässig");
                }
                BufferedImage img = reader.read(0);
                if (img == null) {
                    throw new InvalidImageException("Bild konnte nicht gelesen werden");
                }
                return img;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            throw new InvalidImageException("Bild ist beschädigt oder nicht unterstützt");
        }
    }

    private static BufferedImage scaleDown(BufferedImage src, boolean alpha) {
        int w = src.getWidth();
        int h = src.getHeight();
        double factor = Math.min(1.0, (double) MAX_EDGE / Math.max(w, h));
        int nw = Math.max(1, (int) Math.round(w * factor));
        int nh = Math.max(1, (int) Math.round(h * factor));
        BufferedImage dst = new BufferedImage(nw, nh, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            if (!alpha) {
                g.setColor(java.awt.Color.WHITE);
                g.fillRect(0, 0, nw, nh);
            }
            g.drawImage(src, 0, 0, nw, nh, null);
        } finally {
            g.dispose();
        }
        return dst;
    }

    private static BufferedImage toRgb(BufferedImage img) {
        if (img.getType() == BufferedImage.TYPE_INT_RGB) {
            return img;
        }
        BufferedImage rgb = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            g.setColor(java.awt.Color.WHITE);
            g.fillRect(0, 0, img.getWidth(), img.getHeight());
            g.drawImage(img, 0, 0, null);
        } finally {
            g.dispose();
        }
        return rgb;
    }

    private static byte[] writeJpeg(BufferedImage img, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(bos)) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.write(null, new IIOImage(img, null, null), param);
        } finally {
            writer.dispose();
        }
        return bos.toByteArray();
    }

    private static byte[] writePng(BufferedImage img) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }
}
