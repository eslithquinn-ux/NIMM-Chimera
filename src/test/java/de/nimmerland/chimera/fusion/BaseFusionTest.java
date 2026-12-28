package de.nimmerland.chimera.fusion;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rules Es knows from Project Fusion (values worked out by hand). */
class BaseFusionTest {

    private static List<String> types(String h1, String h2, String b1, String b2) {
        return BaseFusion.types(h1, h2, b1, b2, "normal", "flying");
    }

    @Test
    void statsRoundEachPartOnItsOwn() {
        assertEquals(66 + 33, BaseFusion.baseStat(100, 100));
        assertEquals(53 + 33, BaseFusion.baseStat(80, 101));
        assertEquals(1, BaseFusion.baseStat(1, 1));
    }

    @Test
    void firstTypeFromTheHeadSecondFromTheBody() {
        assertEquals(List.of("ghost", "normal"), types("ghost", null, "normal", null));
        assertEquals(List.of("electric", "water"), types("electric", null, "water", null));
        assertEquals(List.of("fire", "poison"), types("fire", "flying", "grass", "poison"));
    }

    @Test
    void sameTypeTwiceFallsBackToTheBodysFirst() {
        assertEquals(List.of("poison", "grass"), types("poison", null, "grass", "poison"));
        assertEquals(List.of("water"), types("water", null, "water", null));
    }

    @Test
    void normalFlyingHeadsGiveFlying() {
        assertEquals(List.of("flying", "fire"), types("normal", "flying", "fire", null));
        assertEquals(List.of("normal", "fire"), types("normal", null, "fire", null));
    }

    @Test
    void names() {
        assertEquals("Spectrgle", BaseFusion.name("Spectrier", "Smeargle"));
        assertEquals("Raigre", BaseFusion.name("Raikou", "Kyogre"));
        assertEquals("Meew", BaseFusion.name("Mew", "Mew"));
    }

    @Test
    void experienceIsSharedWithoutLosingAPoint() {
        for (int earned : new int[] {0, 1, 2, 7, 1001}) {
            assertEquals(earned, BaseFusion.headShare(earned) + BaseFusion.bodyShare(earned));
        }
        assertEquals(4, BaseFusion.bodyShare(7));
    }

    @Test
    void wonderGuard() {
        assertTrue(BaseFusion.isWonderGuard("wonder_guard"));
        assertTrue(BaseFusion.isWonderGuard("wonderguard"));
        assertFalse(BaseFusion.isWonderGuard("sturdy"));
        assertFalse(BaseFusion.isWonderGuard(null));
    }
}
