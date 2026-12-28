package de.nimmerland.chimera.client.texture;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BasePaletteTest {

    /** Colours in blocks: colour, count, colour, count... */
    private static int[] texture(int... coloursAndCounts) {
        int[] pixels = new int[0];
        for (int i = 0; i < coloursAndCounts.length; i += 2) {
            int from = pixels.length;
            pixels = Arrays.copyOf(pixels, from + coloursAndCounts[i + 1]);
            Arrays.fill(pixels, from, pixels.length, 0xFF000000 | coloursAndCounts[i]);
        }
        return pixels;
    }

    private static boolean purple(int argb) {
        int r = argb >> 16 & 0xFF;
        int g = argb >> 8 & 0xFF;
        int b = argb & 0xFF;
        return b > g + 15 && r > g;
    }

    /** A beige and grey mon in the colours of a purple one: no patch may keep the old beige (Smeargle + Spectrier). */
    @Test
    void wholeAreasChangeColour() {
        int[] beige = texture(0xE8D8B8, 400, 0xD0BC98, 300, 0xB8A480, 100);
        int[] purple = texture(0x6A3A9A, 500, 0x7C4CB0, 300, 0x502880, 200);
        int[] result = BasePalette.recolor(beige, null, purple, null);
        for (int pixel : result) {
            assertTrue(purple(pixel), Integer.toHexString(pixel));
        }
    }

    @Test
    void transparencyStays() {
        int[] base = texture(0xE8D8B8, 10, 0x336699, 10);
        base[3] = 0x00FFFFFF;
        base[4] = 0x80336699;
        int[] result = BasePalette.recolor(base, null, texture(0x6A3A9A, 50), null);
        assertEquals(0, result[3] >>> 24);
        assertEquals(0x80, result[4] >>> 24);
    }

    /** Colours no face shows don't count: a huge unused green field must not turn the fusion green. */
    @Test
    void unusedColoursAreIgnored() {
        int[] donor = texture(0x20C020, 900, 0x6A3A9A, 100);
        float[] use = new float[1000];
        Arrays.fill(use, 900, 1000, 1F);
        int[] result = BasePalette.recolor(texture(0xE8D8B8, 100), null, donor, use);
        assertTrue(purple(result[0]), Integer.toHexString(result[0]));
    }

    @Test
    void emptyTexturesDontFail() {
        assertEquals(0, BasePalette.recolor(new int[0], null, new int[0], null).length);
        int[] clear = new int[16];
        assertEquals(16, BasePalette.recolor(clear, null, clear, null).length);
    }
}
