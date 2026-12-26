/*
 * NIMM Chimera. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.texture;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import de.nimmerland.chimera.fusion.FusionCorruption;

class CorruptedPixelsTest {

    private static int[] texture() {
        int[] argb = new int[64 * 64];
        for (int i = 0; i < argb.length; i++) {
            int x = i % 64;
            int y = i / 64;
            // left half painted, right half empty UV space
            argb[i] = x < 32 ? 0xFF000000 | (x * 4) << 16 | (y * 4) << 8 | 0x40 : 0;
        }
        return argb;
    }

    @Test
    void sameSeedSameResult() {
        int[] a = texture();
        int[] b = texture();
        CorruptedPixels.corrupt(a, 64, 64, 42);
        CorruptedPixels.corrupt(b, 64, 64, 42);
        assertArrayEquals(a, b);
        int[] c = texture();
        CorruptedPixels.corrupt(c, 64, 64, 43);
        assertFalse(Arrays.equals(a, c));
        assertFalse(Arrays.equals(a, texture()));
    }

    @Test
    void emptySpaceStaysEmpty() {
        int[] a = texture();
        CorruptedPixels.corrupt(a, 64, 64, 7);
        for (int y = 0; y < 64; y++) {
            for (int x = 34; x < 64; x++) {
                assertEquals(0, a[y * 64 + x], "pixel " + x + "," + y);
            }
        }
    }

    @Test
    void tinyOrEmptyTexturesAreLeftAlone() {
        int[] tiny = new int[16];
        CorruptedPixels.corrupt(tiny, 4, 4, 1);
        assertArrayEquals(new int[16], tiny);
        int[] empty = new int[64 * 64];
        CorruptedPixels.corrupt(empty, 64, 64, 1);
        assertArrayEquals(new int[64 * 64], empty);
    }

    @Test
    void scrambledNamesAreStableAndKeepLength() {
        String a = FusionCorruption.scramble("Missizard", 99);
        assertEquals(a, FusionCorruption.scramble("Missizard", 99));
        assertEquals("Missizard".length(), a.length());
        assertNotEquals("Missizard", a);
        assertNotEquals("Ab", FusionCorruption.scramble("Ab", 5));
    }
}
