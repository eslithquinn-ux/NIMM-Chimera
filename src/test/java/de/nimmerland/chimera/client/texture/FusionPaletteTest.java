package de.nimmerland.chimera.client.texture;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FusionPaletteTest {

    private static int[] texture(int[] colors, int[] counts) {
        int total = Arrays.stream(counts).sum();
        int[] pixels = new int[total];
        int i = 0;
        for (int c = 0; c < colors.length; c++) {
            for (int n = 0; n < counts[c]; n++) {
                pixels[i++] = 0xFF000000 | colors[c];
            }
        }
        return pixels;
    }

    private static boolean contains(int[] pixels, int rgb) {
        for (int pixel : pixels) {
            if ((pixel & 0xFFFFFF) == rgb) {
                return true;
            }
        }
        return false;
    }

    /** Voltorb-like palette: half red, half white. The white must reach the fusion now. */
    @Test
    void bigWhiteAreasArePaletteColours() {
        int[] voltorb = texture(new int[] {0x8E1C1C, 0xD83030, 0xF0F0F0, 0xFFFFFF, 0x101010},
                new int[] {150, 300, 200, 250, 100});
        int[] pikachu = texture(new int[] {0x8A6A10, 0xD8B020, 0xF8D838, 0xFFF080, 0x101010},
                new int[] {100, 300, 300, 200, 100});
        int[] fused = FusionPalette.recolor(pikachu, voltorb);
        assertTrue(contains(fused, 0xF0F0F0) || contains(fused, 0xFFFFFF), "white from the palette should show up");
        assertTrue(contains(fused, 0xD83030), "red from the palette should still show up");
        assertTrue(contains(fused, 0x101010), "outlines stay untouched");
    }

    /** Small white details (eye shine) are still not palette colours. */
    @Test
    void smallWhiteDetailsAreIgnored() {
        int[] charmander = texture(new int[] {0xA04010, 0xE06020, 0xF8A050, 0xFFFFFF, 0x101010},
                new int[] {300, 400, 250, 20, 30});
        int[] bulbasaur = texture(new int[] {0x205040, 0x40A080, 0x80D0B0, 0x101010},
                new int[] {300, 400, 270, 30});
        int[] fused = FusionPalette.recolor(bulbasaur, charmander);
        assertFalse(contains(fused, 0xFFFFFF), "a 2% eye shine must not become a body colour");
    }
}
