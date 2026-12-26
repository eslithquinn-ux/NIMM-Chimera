/*
 * NIMM Chimera - genetics layer. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.genetics;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * A Chimera's permanent genetic identity: a 64-bit seed and a rarity.
 *
 * Stored server-side ({@link ChimeraGenomeStorage}) in the Pokémon's persistentData (so it survives restarts, the PC, trades and evolution, the same
 * way the fusion data does) and published to clients as two aspects, which Cobblemon already syncs everywhere
 * (world, party, PC, summary). The client only reads it to decide which inherited parts to draw.
 *
 * Expression rules (which donor parts a rarity may show) live in {@link #expression}, so the server and client agree.
 */
public record ChimeraGenome(long seed, Rarity rarity) {

    /** persistentData key, separate from the fusion data so the two can evolve independently. */
    public static final String KEY = "nimm_chimera_genome";
    public static final String SEED_ASPECT_PREFIX = "chimera-seed-";
    public static final String RARITY_ASPECT_PREFIX = "chimera-rarity-";


    /** Genetic rarity, independent of legendary/mythical status. Weights are per 1000 rolls. */
    public enum Rarity {
        COMMON(500),
        UNCOMMON(280),
        RARE(150),
        EPIC(60),
        LEGENDARY(10);

        private final int weight;

        Rarity(int weight) {
            this.weight = weight;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Rarity byId(String id) {
            for (Rarity rarity : values()) {
                if (rarity.id().equals(id)) {
                    return rarity;
                }
            }
            return null;
        }

        static Rarity roll(RandomGenerator random) {
            int total = 0;
            for (Rarity rarity : values()) {
                total += rarity.weight;
            }
            int pick = random.nextInt(total);
            for (Rarity rarity : values()) {
                pick -= rarity.weight;
                if (pick < 0) {
                    return rarity;
                }
            }
            return COMMON;
        }
    }

    /** A brand-new random genome (on fusing, or for a wild Chimera). */
    public static ChimeraGenome random(RandomGenerator random) {
        long seed = random.nextLong();
        return new ChimeraGenome(seed, Rarity.roll(new Random(seed ^ 0x5DEECE66DL)));
    }

    /**
     * The genome a pair always gets in the Fusion Station: fixed per head + body (and per world, through the salt), so
     * the preview shows exactly what the fusion will be, and separating and fusing again can't reroll it. Swapping
     * head and body is a different pair, so a different genome.
     */
    public static ChimeraGenome forPair(long salt, java.util.UUID head, java.util.UUID body) {
        long mixed = salt;
        mixed = mix(mixed ^ head.getMostSignificantBits());
        mixed = mix(mixed ^ head.getLeastSignificantBits());
        mixed = mix(mixed ^ Long.rotateLeft(body.getMostSignificantBits(), 17));
        mixed = mix(mixed ^ Long.rotateLeft(body.getLeastSignificantBits(), 31));
        return new ChimeraGenome(mixed, Rarity.roll(new Random(mixed ^ 0x5DEECE66DL)));
    }

    /** SplitMix64 finaliser. */
    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    // ---- Aspects (what clients see) ----

    public void addAspects(Set<String> aspects) {
        aspects.add(SEED_ASPECT_PREFIX + Long.toHexString(seed));
        aspects.add(RARITY_ASPECT_PREFIX + rarity.id());
    }

    /** The genome carried by a set of aspects, or null (not a Chimera, or a preview without genetics). */
    public static ChimeraGenome fromAspects(Collection<String> aspects) {
        Long seed = null;
        Rarity rarity = null;
        for (String aspect : aspects) {
            if (aspect.startsWith(SEED_ASPECT_PREFIX)) {
                try {
                    seed = Long.parseUnsignedLong(aspect.substring(SEED_ASPECT_PREFIX.length()), 16);
                } catch (NumberFormatException ignored) {
                    // a malformed aspect is just ignored
                }
            } else if (aspect.startsWith(RARITY_ASPECT_PREFIX)) {
                rarity = Rarity.byId(aspect.substring(RARITY_ASPECT_PREFIX.length()));
            }
        }
        return seed == null || rarity == null ? null : new ChimeraGenome(seed, rarity);
    }

    // ---- Expression: which inherited parts show ----

    /**
     * Which of the donor's compatible parts this genome expresses.
     *
     * @param neck    the donor's head accessories (horns, ears, manes, crests) go with the grafted head
     * @param majors  the major part groups that are inherited (e.g. "wing", "tail", "fin", "limbs")
     */
    public record Expression(boolean neck, Set<String> majors) {
    }

    /** The head counts as one gene like any other part group: a Chimera doesn't always get the donor's head. */
    public static final String HEAD = "head";
    /** Head-feature genes (same prefix as FusionGraft.CROWN). */
    public static final String CROWN_PREFIX = "crown_";

    /**
     * Picks the inherited genes from the groups that actually FIT this pair (the caller only passes groups the
     * graft engine found a place for, the head included), so a trait that would look broken is never rolled.
     * Every Chimera inherits at least one gene; the colours always mix.
     *
     *  - Common: 1 gene, Uncommon: 2, Rare: 3, Epic: 4, Legendary: every gene that fits
     *  - head features on the base's own head ("crown_horn"...) and the donor's whole head exclude each other: the
     *    donor's head brings its own features. The first one rolled wins, the others don't use up a gene
     */
    public Expression expression(Collection<String> availableMajors) {
        return expression(availableMajors, null);
    }

    /**
     * @param first a gene that, if available, is always expressed first (Chimera Fusions: the donor's most striking
     *              feature); the others are rolled as before
     */
    public Expression expression(Collection<String> availableMajors, String first) {
        List<String> majors = new ArrayList<>(availableMajors);
        majors.sort(null); // same order on every client, whatever the map order
        int count = switch (rarity) {
            case COMMON -> 1;
            case UNCOMMON -> 2;
            case RARE -> 3;
            case EPIC -> 4;
            case LEGENDARY -> majors.size();
        };
        Random random = new Random(seed);
        java.util.Collections.shuffle(majors, random);
        if (first != null && majors.remove(first)) {
            majors.add(0, first);
        }
        Set<String> chosen = new java.util.HashSet<>();
        boolean head = false;
        boolean crown = false;
        for (String gene : majors) {
            if (chosen.size() >= count) {
                break;
            }
            boolean isCrown = gene.startsWith(CROWN_PREFIX);
            if (isCrown && head || gene.equals(HEAD) && crown) {
                continue;
            }
            head |= gene.equals(HEAD);
            crown |= isCrown;
            chosen.add(gene);
        }
        return new Expression(chosen.contains(HEAD), chosen);
    }

    /** A per-trait random value in [0, 1) that never changes for this genome (for sizes, tints...). */
    public float gene(String trait) {
        long mixed = seed ^ (trait.hashCode() * 0x9E3779B97F4A7C15L);
        return new Random(mixed).nextFloat();
    }
}
