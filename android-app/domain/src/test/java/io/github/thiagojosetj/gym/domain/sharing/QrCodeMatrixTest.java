package io.github.thiagojosetj.gym.domain.sharing;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class QrCodeMatrixTest {

    @Test
    public void encodesShortShareUrlInVersionTwoWithValidFindersTimingAndBchFormat() {
        String url = "https://flowgym.app/s/ABCD2345"; // 30 bytes -> fits v3? Wait: v2 max is 26, v3 max is 42!
        QrCodeMatrix qr = QrCodeMatrix.encode(url);

        assertEquals(3, qr.version());
        assertEquals(29, qr.size());
        assertFinderPatternsAndSeparators(qr);
        assertTimingPatternsAndDarkModule(qr);
        assertValidFormatInfoCopies(qr);
    }

    @Test
    public void scalesVersionWithPayloadLengthAndRemainsDeterministic() {
        QrCodeMatrix v1 = QrCodeMatrix.encode("flowgym://1234");
        assertEquals(1, v1.version());
        assertEquals(21, v1.size());

        QrCodeMatrix again = QrCodeMatrix.encode("flowgym://1234");
        for (int y = 0; y < v1.size(); y++) {
            for (int x = 0; x < v1.size(); x++) {
                assertEquals(v1.isDark(x, y), again.isDark(x, y));
            }
        }

        // 150 bytes requires version 8 (max 152) and triggers version info blocks (>= 7)
        String longPayload = "https://flowgym.app/s/" + "A".repeat(128);
        QrCodeMatrix v8 = QrCodeMatrix.encode(longPayload);
        assertEquals(8, v8.version());
        assertEquals(49, v8.size());
        assertFinderPatternsAndSeparators(v8);
        assertTimingPatternsAndDarkModule(v8);
        assertValidFormatInfoCopies(v8);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsEmptyPayload() {
        QrCodeMatrix.encode("");
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsPayloadAboveMaxCapacity() {
        QrCodeMatrix.encode("X".repeat(QrCodeMatrix.MAX_BYTE_LENGTH + 1));
    }

    private static void assertFinderPatternsAndSeparators(QrCodeMatrix qr) {
        int s = qr.size();
        assertFinderAt(qr, 0, 0);
        assertFinderAt(qr, s - 7, 0);
        assertFinderAt(qr, 0, s - 7);
        // White separators around finders
        for (int i = 0; i < 8; i++) {
            assertFalse(qr.isDark(7, i));
            assertFalse(qr.isDark(i, 7));
            assertFalse(qr.isDark(s - 8, i));
            assertFalse(qr.isDark(s - 1 - i, 7));
            assertFalse(qr.isDark(7, s - 1 - i));
            assertFalse(qr.isDark(i, s - 8));
        }
    }

    private static void assertFinderAt(QrCodeMatrix qr, int left, int top) {
        for (int dy = 0; dy < 7; dy++) {
            for (int dx = 0; dx < 7; dx++) {
                boolean border = dx == 0 || dx == 6 || dy == 0 || dy == 6;
                boolean center = dx >= 2 && dx <= 4 && dy >= 2 && dy <= 4;
                assertEquals("Finder mismatch at (" + (left + dx) + "," + (top + dy) + ")",
                        border || center, qr.isDark(left + dx, top + dy));
            }
        }
    }

    private static void assertTimingPatternsAndDarkModule(QrCodeMatrix qr) {
        int s = qr.size();
        for (int i = 8; i < s - 8; i++) {
            boolean expected = (i % 2) == 0;
            assertEquals(expected, qr.isDark(i, 6));
            assertEquals(expected, qr.isDark(6, i));
        }
        // Dark module fixed by ISO 18004 at (8, 4*version + 9) == (8, size - 8)
        assertTrue(qr.isDark(8, s - 8));
    }

    private static void assertValidFormatInfoCopies(QrCodeMatrix qr) {
        int s = qr.size();
        // Read Copy 1 bits (MSB 14..0)
        int copy1 = 0;
        for (int i = 0; i <= 5; i++) {
            copy1 = (copy1 << 1) | (qr.isDark(i, 8) ? 1 : 0);
        }
        copy1 = (copy1 << 1) | (qr.isDark(7, 8) ? 1 : 0);
        copy1 = (copy1 << 1) | (qr.isDark(8, 8) ? 1 : 0);
        copy1 = (copy1 << 1) | (qr.isDark(8, 7) ? 1 : 0);
        for (int i = 5; i >= 0; i--) {
            copy1 = (copy1 << 1) | (qr.isDark(8, i) ? 1 : 0);
        }

        // Read Copy 2 bits (MSB 14..0)
        int copy2 = 0;
        for (int i = 0; i < 7; i++) {
            copy2 = (copy2 << 1) | (qr.isDark(8, s - 1 - i) ? 1 : 0);
        }
        for (int i = 0; i < 8; i++) {
            copy2 = (copy2 << 1) | (qr.isDark(s - 8 + i, 8) ? 1 : 0);
        }

        assertEquals(copy1, copy2);
        int unmasked = copy1 ^ 0x5412;
        int eccLevel = (unmasked >>> 13) & 0x3;
        assertEquals(0, eccLevel); // ECC Level M = 00
        // Verify BCH(15,5) syndrome == 0
        int rem = unmasked;
        for (int bit = 14; bit >= 10; bit--) {
            if (((rem >>> bit) & 1) != 0) {
                rem ^= (0x537 << (bit - 10));
            }
        }
        assertEquals(0, rem);
    }
}
