package at.findme.qr;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;

import com.google.zxing.common.BitMatrix;

import at.findme.item.ItemType;

/** Druckfähige Etiketten als Vektor-PDF (C04–C07). */
@Service
public class LabelPdfService {

    private static final float MM = 72f / 25.4f;
    private static final Color FINDME_COLOR = new Color(0x0F, 0x76, 0x6E);
    private static final Color CONTACTME_COLOR = new Color(0x43, 0x38, 0xCA);
    private static final Color TEXT_COLOR = new Color(0x1F, 0x29, 0x37);
    private static final Color CUT_COLOR = new Color(0xBB, 0xBB, 0xBB);

    /** Inhalt eines Etiketts. */
    public record LabelSpec(String url, ItemType type, String labelText, String language, String footnote) {
    }

    private final QrImageService qr;

    public LabelPdfService(QrImageService qr) {
        this.qr = qr;
    }

    /** Einzelnes Etikett auf einer Seite in Etikettengröße mit 5 mm Rand. */
    public byte[] single(LabelSpec spec, LabelSize size) {
        float margin = 5 * MM;
        float w = (float) size.widthMm() * MM;
        float h = (float) size.heightMm() * MM;
        try (PDDocument doc = newDocument()) {
            PDPage page = new PDPage(new PDRectangle(w + 2 * margin, h + 2 * margin));
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawLabel(cs, spec, size, margin, margin + h);
            }
            return save(doc);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Mehrere Etiketten auf A4-Bögen (C06). */
    public byte[] sheet(List<LabelSpec> specs, LabelSize size) {
        List<LabelLayout.Slot> slots = LabelLayout.layout(size, specs.size());
        try (PDDocument doc = newDocument()) {
            PDPage page = null;
            PDPageContentStream cs = null;
            int currentPage = -1;
            try {
                for (int i = 0; i < specs.size(); i++) {
                    LabelLayout.Slot slot = slots.get(i);
                    if (slot.page() != currentPage) {
                        if (cs != null) {
                            cs.close();
                        }
                        page = new PDPage(PDRectangle.A4);
                        doc.addPage(page);
                        cs = new PDPageContentStream(doc, page);
                        currentPage = slot.page();
                    }
                    float x = (float) slot.xMm() * MM;
                    float top = PDRectangle.A4.getHeight() - (float) slot.yMm() * MM;
                    drawLabel(cs, specs.get(i), size, x, top);
                }
            } finally {
                if (cs != null) {
                    cs.close();
                }
            }
            if (specs.isEmpty()) {
                doc.addPage(new PDPage(PDRectangle.A4));
            }
            return save(doc);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static PDDocument newDocument() {
        PDDocument doc = new PDDocument();
        PDDocumentInformation info = new PDDocumentInformation();
        info.setTitle("FindMe & ContactMe Etiketten");
        info.setProducer("FindMe & ContactMe – HNP DataTech Consulting GmbH");
        doc.setDocumentInformation(info);
        return doc;
    }

    private static byte[] save(PDDocument doc) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.save(out);
        return out.toByteArray();
    }

    /** Zeichnet ein Etikett; (x, top) ist die linke obere Ecke in PDF-Punkten. */
    private void drawLabel(PDPageContentStream cs, LabelSpec spec, LabelSize size, float x, float top) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        float w = (float) size.widthMm() * MM;
        float h = (float) size.heightMm() * MM;
        float s = (float) (size.widthMm() / 48.0);
        boolean contact = spec.type() == ItemType.CONTACTME;
        boolean en = "en".equals(spec.language());
        Color brand = contact ? CONTACTME_COLOR : FINDME_COLOR;

        // Schnittkontur
        cs.setStrokingColor(CUT_COLOR);
        cs.setLineWidth(0.4f);
        cs.addRect(x, top - h, w, h);
        cs.stroke();

        float pad = 2.5f * MM * s;
        float cursor = top - pad;

        String title = contact ? "ContactMe" : "FindMe";
        String question = contact ? (en ? "Want to reach me?" : "Du möchtest mich erreichen?")
                : (en ? "Did you find me?" : "Hast du mich gefunden?");
        String cta = contact ? "Scan & contact" : "Scan & return";
        String sub = contact ? (en ? "Simple and anonymous." : "Einfach und anonym.")
                : (en ? "Contact my owner." : "Kontaktiere meinen Besitzer.");

        float titleSize = 13f * s;
        cursor -= titleSize * 0.8f;
        centered(cs, bold, titleSize, brand, title, x, w, cursor);
        float qSize = 6.5f * s;
        cursor -= qSize * 1.5f;
        centered(cs, regular, qSize, TEXT_COLOR, question, x, w, cursor);
        cursor -= qSize * 0.9f;

        float qrSide = w - 2 * pad;
        float qrTop = cursor;
        drawMatrix(cs, qr.matrix(spec.url(), 0, 2), x + pad, qrTop - qrSide, qrSide);
        cursor = qrTop - qrSide;

        float ctaSize = 9f * s;
        cursor -= ctaSize * 1.15f;
        centered(cs, bold, ctaSize, brand, cta, x, w, cursor);
        float subSize = 5.8f * s;
        cursor -= subSize * 1.45f;
        centered(cs, regular, subSize, TEXT_COLOR, sub, x, w, cursor);
        float bottomLimit = top - h + pad * 0.6f;
        if (spec.labelText() != null && !spec.labelText().isBlank()) {
            float lSize = 6.5f * s;
            float y = cursor - lSize * 1.5f;
            if (y > bottomLimit) {
                centered(cs, bold, lSize, TEXT_COLOR, spec.labelText(), x, w, y);
                cursor = y;
            }
        }
        if (spec.footnote() != null && !spec.footnote().isBlank()) {
            float fSize = 4.2f * s;
            float y = cursor - fSize * 1.6f;
            if (y > bottomLimit) {
                centered(cs, regular, fSize, CUT_COLOR.darker(), spec.footnote(), x, w, y);
            }
        }
    }

    private static void drawMatrix(PDPageContentStream cs, BitMatrix m, float x, float y, float side) throws IOException {
        int n = m.getWidth();
        float module = side / n;
        cs.setNonStrokingColor(Color.BLACK);
        for (int row = 0; row < n; row++) {
            int col = 0;
            while (col < n) {
                if (m.get(col, row)) {
                    int start = col;
                    while (col < n && m.get(col, row)) {
                        col++;
                    }
                    // kleine Überlappung verhindert Haarlinien zwischen Modulen
                    cs.addRect(x + start * module, y + (n - row - 1) * module, (col - start) * module + 0.05f, module + 0.05f);
                } else {
                    col++;
                }
            }
        }
        cs.fill();
    }

    private static void centered(PDPageContentStream cs, PDType1Font font, float size, Color color, String raw,
                                 float x, float w, float baseline) throws IOException {
        String text = fit(font, size, safe(font, raw), w * 0.94f);
        float tw = width(font, size, text);
        cs.beginText();
        cs.setFont(font, size);
        cs.setNonStrokingColor(color);
        cs.newLineAtOffset(x + (w - tw) / 2f, baseline);
        cs.showText(text);
        cs.endText();
    }

    static float width(PDType1Font font, float size, String text) throws IOException {
        return font.getStringWidth(text) / 1000f * size;
    }

    /** Ersetzt Zeichen, die in der Standardschrift (WinAnsi) nicht darstellbar sind. */
    static String safe(PDType1Font font, String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        text.codePoints().forEach(cp -> {
            String ch = new String(Character.toChars(cp));
            try {
                font.encode(ch);
                sb.append(ch);
            } catch (IllegalArgumentException | IOException e) {
                sb.append('?');
            }
        });
        return sb.toString().replaceAll("[\\r\\n\\t]", " ");
    }

    private static String fit(PDType1Font font, float size, String text, float maxWidth) throws IOException {
        if (width(font, size, text) <= maxWidth) {
            return text;
        }
        String t = text;
        while (t.length() > 1 && width(font, size, t + "…") > maxWidth) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "…";
    }
}
