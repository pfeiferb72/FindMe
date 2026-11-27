package at.findme.qr;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.EnumMap;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

/** QR-Code-Erzeugung mit ZXing (PNG, SVG, Matrix für Vektor-PDF). */
@Service
public class QrImageService {

    public static final int MAX_PNG_SIZE = 2000;

    public BitMatrix matrix(String text, int sizePx, int margin) {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, margin);
        hints.put(EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());
        try {
            return new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints);
        } catch (WriterException e) {
            throw new IllegalStateException("QR-Code konnte nicht erzeugt werden", e);
        }
    }

    public byte[] png(String text, int sizePx) {
        int size = Math.max(64, Math.min(sizePx, MAX_PNG_SIZE));
        BitMatrix m = matrix(text, size, 4);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            MatrixToImageWriter.writeToStream(m, "PNG", out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    public String pngDataUrl(String text, int sizePx) {
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(png(text, sizePx));
    }

    /** Vektorgrafik: ein Pfad, pro Zeile zusammenhängende Module als Rechteck. */
    public String svg(String text) {
        BitMatrix m = matrix(text, 0, 4);
        int w = m.getWidth();
        int h = m.getHeight();
        StringBuilder path = new StringBuilder();
        for (int y = 0; y < h; y++) {
            int x = 0;
            while (x < w) {
                if (m.get(x, y)) {
                    int start = x;
                    while (x < w && m.get(x, y)) {
                        x++;
                    }
                    path.append('M').append(start).append(' ').append(y)
                            .append('h').append(x - start).append("v1h-").append(x - start).append('z');
                } else {
                    x++;
                }
            }
        }
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + w + " " + h + "\" width=\"" + (w * 10)
                + "\" height=\"" + (h * 10) + "\" shape-rendering=\"crispEdges\">"
                + "<rect width=\"" + w + "\" height=\"" + h + "\" fill=\"#ffffff\"/>"
                + "<path fill=\"#000000\" d=\"" + path + "\"/></svg>\n";
    }
}
