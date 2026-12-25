package de.nimmerland.chimera.genetics;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChimeraGenomeTest {

    private static final List<String> FITTING = List.of("wing", "tail", "fin", "limbs", ChimeraGenome.HEAD);

    @Test
    void aspectsRoundTrip() {
        ChimeraGenome genome = new ChimeraGenome(-123456789012345L, ChimeraGenome.Rarity.EPIC);
        Set<String> aspects = new HashSet<>(Set.of("fusionmon-fusion", "shiny"));
        genome.addAspects(aspects);
        assertEquals(genome, ChimeraGenome.fromAspects(aspects));
    }

    @Test
    void noGenomeWithoutAspects() {
        assertEquals(null, ChimeraGenome.fromAspects(Set.of("fusionmon-fusion")));
    }

    @Test
    void sameGenomeAlwaysExpressesTheSame() {
        ChimeraGenome genome = new ChimeraGenome(42L, ChimeraGenome.Rarity.RARE);
        assertEquals(genome.expression(FITTING), genome.expression(List.of("limbs", ChimeraGenome.HEAD, "fin", "tail", "wing")));
    }

    @Test
    void rarityGatesParts() {
        assertEquals(1, new ChimeraGenome(1L, ChimeraGenome.Rarity.COMMON).expression(FITTING).majors().size());
        assertEquals(2, new ChimeraGenome(1L, ChimeraGenome.Rarity.UNCOMMON).expression(FITTING).majors().size());
        assertEquals(3, new ChimeraGenome(1L, ChimeraGenome.Rarity.RARE).expression(FITTING).majors().size());
        assertEquals(4, new ChimeraGenome(1L, ChimeraGenome.Rarity.EPIC).expression(FITTING).majors().size());
        assertEquals(5, new ChimeraGenome(1L, ChimeraGenome.Rarity.LEGENDARY).expression(FITTING).majors().size());
    }

    @Test
    void headIsAGeneLikeTheOthers() {
        int withHead = 0;
        for (long seed = 0; seed < 500; seed++) {
            ChimeraGenome.Expression e = new ChimeraGenome(seed, ChimeraGenome.Rarity.COMMON).expression(FITTING);
            assertEquals(e.majors().contains(ChimeraGenome.HEAD), e.neck(), "accessories go with the head");
            if (e.neck()) withHead++;
        }
        assertTrue(withHead > 50 && withHead < 150, "Common gets the head about 1 in 5: " + withHead);
    }

    @Test
    void onlyPartsThatFitAreChosen() {
        for (long seed = 0; seed < 200; seed++) {
            Set<String> chosen = new ChimeraGenome(seed, ChimeraGenome.Rarity.LEGENDARY).expression(List.of("tail")).majors();
            assertEquals(Set.of("tail"), chosen);
        }
    }

    @Test
    void differentSeedsGiveDifferentResults() {
        Set<Set<String>> seen = new HashSet<>();
        for (long seed = 0; seed < 50; seed++) {
            seen.add(new ChimeraGenome(seed, ChimeraGenome.Rarity.RARE).expression(FITTING).majors());
        }
        assertTrue(seen.size() > 1, "the same pair should not always inherit the same part");
    }

    @Test
    void rarityDistributionRoughlyMatchesWeights() {
        Random random = new Random(7);
        int legendary = 0;
        int common = 0;
        for (int i = 0; i < 20000; i++) {
            ChimeraGenome.Rarity rarity = ChimeraGenome.random(random).rarity();
            if (rarity == ChimeraGenome.Rarity.LEGENDARY) legendary++;
            if (rarity == ChimeraGenome.Rarity.COMMON) common++;
        }
        assertTrue(legendary > 100 && legendary < 320, "legendary ~1%: " + legendary);
        assertTrue(common > 9000 && common < 11000, "common ~50%: " + common);
    }

    @Test
    void stationGenomeIsFixedPerPairAndDiffersWhenSwapped() {
        java.util.UUID a = new java.util.UUID(1, 2);
        java.util.UUID b = new java.util.UUID(3, 4);
        assertEquals(ChimeraGenome.forPair(99, a, b), ChimeraGenome.forPair(99, a, b), "preview == result");
        assertFalse(ChimeraGenome.forPair(99, a, b).equals(ChimeraGenome.forPair(99, b, a)), "swap = other genome");
        assertFalse(ChimeraGenome.forPair(99, a, b).equals(ChimeraGenome.forPair(100, a, b)), "other world");
    }

    @Test
    void stationGenomeRaritiesStillFollowWeights() {
        Random random = new Random(3);
        int legendary = 0;
        for (int i = 0; i < 20000; i++) {
            java.util.UUID head = new java.util.UUID(random.nextLong(), random.nextLong());
            java.util.UUID body = new java.util.UUID(random.nextLong(), random.nextLong());
            if (ChimeraGenome.forPair(12345, head, body).rarity() == ChimeraGenome.Rarity.LEGENDARY) legendary++;
        }
        assertTrue(legendary > 100 && legendary < 320, "legendary ~1%: " + legendary);
    }

    @Test
    void unknownModeFallsBackToChimera() {
        assertEquals(FusionMode.CHIMERA, FusionMode.byOrdinal(-1));
        assertEquals(FusionMode.CHIMERA, FusionMode.byOrdinal(42));
        assertEquals(FusionMode.BASE, FusionMode.byOrdinal(0));
        assertEquals(FusionMode.CHAOS, FusionMode.byOrdinal(1));
    }

    @Test
    void savedNamesKeepOldFusions() {
        // Before the tiers: HEAD_BODY = colour fusion (Base), CHIMERA = parts swap (now Chaos)
        assertEquals(FusionMode.BASE, FusionMode.byName("HEAD_BODY"));
        assertEquals(FusionMode.CHAOS, FusionMode.byName("CHIMERA"));
        for (FusionMode mode : FusionMode.values()) {
            assertEquals(mode, FusionMode.byName(mode.storageName()));
        }
        assertEquals(null, FusionMode.byName("nonsense"));
    }

    @Test
    void donorHeadAndHeadFeaturesExcludeEachOther() {
        List<String> genes = List.of(ChimeraGenome.HEAD, "crown_horn", "crown_ear", "tail", "wing");
        for (long seed = 0; seed < 2000; seed++) {
            for (ChimeraGenome.Rarity rarity : ChimeraGenome.Rarity.values()) {
                Set<String> chosen = new ChimeraGenome(seed, rarity).expression(genes).majors();
                boolean crown = chosen.stream().anyMatch(gene -> gene.startsWith(ChimeraGenome.CROWN_PREFIX));
                assertTrue(!(crown && chosen.contains(ChimeraGenome.HEAD)), chosen.toString());
                assertTrue(!chosen.isEmpty());
            }
        }
    }
}
