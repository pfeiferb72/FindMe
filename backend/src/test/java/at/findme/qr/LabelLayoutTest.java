package at.findme.qr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class LabelLayoutTest {

    @Test
    void labelsFitOnA4() {
        for (LabelSize size : LabelSize.values()) {
            List<LabelLayout.Slot> slots = LabelLayout.layout(size, LabelLayout.perPage(size));
            for (LabelLayout.Slot s : slots) {
                assertEquals(0, s.page());
                assertTrue(s.xMm() >= 0 && s.xMm() + size.widthMm() <= LabelLayout.A4_WIDTH_MM + 1e-9, size + " x");
                assertTrue(s.yMm() >= LabelLayout.MARGIN_MM - 1e-9
                        && s.yMm() + size.heightMm() <= LabelLayout.A4_HEIGHT_MM - LabelLayout.MARGIN_MM + 1e-9, size + " y");
            }
        }
    }

    @Test
    void overflowGoesToNextPage() {
        int perPage = LabelLayout.perPage(LabelSize.MEDIUM);
        List<LabelLayout.Slot> slots = LabelLayout.layout(LabelSize.MEDIUM, perPage + 1);
        assertEquals(1, slots.get(perPage).page());
        assertEquals(slots.get(0).xMm(), slots.get(perPage).xMm(), 1e-9);
        assertTrue(perPage >= 12, "mindestens 12 mittlere Etiketten pro A4-Seite");
    }

    @Test
    void parseFallsBackToMedium() {
        assertEquals(LabelSize.SMALL, LabelSize.parse("small"));
        assertEquals(LabelSize.MEDIUM, LabelSize.parse("xxl"));
        assertEquals(LabelSize.MEDIUM, LabelSize.parse(null));
    }
}
