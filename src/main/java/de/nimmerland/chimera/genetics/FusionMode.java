/*
 * NIMM Chimera - fusion modes. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.genetics;

/**
 * How a fusion is built: Es's three tiers (2026-12-25). Chosen in the Chimera Lab; stored per fusion by name.
 * The ordinals are sent over the network, so new modes go at the end.
 */
public enum FusionMode {
    /** Tier 1, Base Fusion: the base's own model in the donor's colours (like Project Fusion), nothing grafted. */
    BASE,
    /**
     * Tier 3, Chaos Fusion: anything goes. A genome picks which donor parts replace the base's: head, tail, limbs,
     * every class of extra part (wings, fins...) and, on the base's own head, horns, ears, manes and crests.
     */
    CHAOS,
    /**
     * Tier 2, Chimera Fusion (the Infinite Fusion look): the base's whole form stays (model, skeleton, animations), in
     * the donor's colours, and a genome picks which of the donor's features grow onto it.
     */
    CHIMERA;

    public static FusionMode byOrdinal(int ordinal) {
        FusionMode[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : CHIMERA;
    }

    /**
     * The name saved on a fusion. Chimera Fusions are saved as "MERGE": before the tiers, "CHIMERA" was the parts
     * swap that is now Chaos, and old fusions must keep their look.
     */
    public String storageName() {
        return this == CHIMERA ? "MERGE" : name();
    }

    /** A saved name, also the ones from before the tiers: HEAD_BODY was Base, CHIMERA was the parts swap (Chaos). */
    public static FusionMode byName(String name) {
        return switch (name) {
            case "BASE", "HEAD_BODY" -> BASE;
            case "MERGE" -> CHIMERA;
            case "CHAOS", "CHIMERA" -> CHAOS;
            default -> null;
        };
    }

    /** Fusions made with a genome (Chimera and Chaos); Base Fusions have none. */
    public boolean genetic() {
        return this != BASE;
    }
}
