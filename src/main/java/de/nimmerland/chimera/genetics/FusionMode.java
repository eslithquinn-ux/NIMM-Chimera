/*
 * NIMM Chimera - fusion modes. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.genetics;

/** How a fusion is built. Chosen in the Fusion Station; stored per fusion. */
public enum FusionMode {
    /** Classic head + body fusion: the donor's head and every part that fits, always the same for a pair. */
    HEAD_BODY,
    /** Chimera fusion: a genome (seed + rarity) decides which of the donor's fitting parts are inherited. */
    CHIMERA;

    public static FusionMode byOrdinal(int ordinal) {
        FusionMode[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : CHIMERA;
    }
}
