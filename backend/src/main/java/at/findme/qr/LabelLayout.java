package at.findme.qr;

import java.util.ArrayList;
import java.util.List;

/** Berechnet die Anordnung von Etiketten auf A4-Bögen (C06). Einheit: Millimeter, Ursprung oben links. */
public final class LabelLayout {

    public static final double A4_WIDTH_MM = 210.0;
    public static final double A4_HEIGHT_MM = 297.0;
    public static final double MARGIN_MM = 10.0;
    public static final double GAP_MM = 4.0;

    private LabelLayout() {
    }

    /** Position eines Etiketts. */
    public record Slot(int page, double xMm, double yMm) {
    }

    public static int columns(LabelSize size) {
        return Math.max(1, (int) Math.floor((A4_WIDTH_MM - 2 * MARGIN_MM + GAP_MM) / (size.widthMm() + GAP_MM)));
    }

    public static int rows(LabelSize size) {
        return Math.max(1, (int) Math.floor((A4_HEIGHT_MM - 2 * MARGIN_MM + GAP_MM) / (size.heightMm() + GAP_MM)));
    }

    public static int perPage(LabelSize size) {
        return columns(size) * rows(size);
    }

    /** Liefert für {@code count} Etiketten die Positionen; das Raster ist horizontal zentriert. */
    public static List<Slot> layout(LabelSize size, int count) {
        int cols = columns(size);
        int rows = rows(size);
        double usedWidth = cols * size.widthMm() + (cols - 1) * GAP_MM;
        double offsetX = (A4_WIDTH_MM - usedWidth) / 2.0;
        List<Slot> slots = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int page = i / (cols * rows);
            int idx = i % (cols * rows);
            int r = idx / cols;
            int c = idx % cols;
            slots.add(new Slot(page,
                    offsetX + c * (size.widthMm() + GAP_MM),
                    MARGIN_MM + r * (size.heightMm() + GAP_MM)));
        }
        return slots;
    }
}
