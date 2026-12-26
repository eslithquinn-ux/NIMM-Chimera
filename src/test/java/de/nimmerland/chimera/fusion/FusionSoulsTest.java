/*
 * NIMM Chimera - which typings can't be fused. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.fusion;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FusionSoulsTest {

    @Test
    void onlyStellarHasNoSoul() {
        assertTrue(FusionSouls.isSoullessTyping(List.of("stellar")));
        assertTrue(FusionSouls.isSoullessTyping(List.of("dragon", "Stellar")));
        assertFalse(FusionSouls.isSoullessTyping(List.of("glitch", "soul")));
        assertFalse(FusionSouls.isSoullessTyping(List.of("normal")));
        assertFalse(FusionSouls.isSoullessTyping(List.of()));
    }

    @Test
    void everyLineShowsButNeverTwiceInARow() {
        SplittableRandom random = new SplittableRandom(1);
        Set<Integer> seen = new HashSet<>();
        int last = 0;
        for (int i = 0; i < 1000; i++) {
            int line = FusionSouls.nextLine(last, random);
            assertNotEquals(last, line);
            assertTrue(line >= 1 && line <= FusionSouls.LINES, "line " + line);
            seen.add(line);
            last = line;
        }
        assertEquals(FusionSouls.LINES, seen.size());
    }
}
