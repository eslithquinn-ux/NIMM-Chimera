/*
 * NIMM Chimera - Stellar Pokémon can't be fused. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.fusion;

import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.pokemon.Pokemon;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

/**
 * Es (2026-12-26): "stellar pokemon cannot be fused"; who tries gets one of five random lines ("you cant fuse a
 * soul that does not exist", "this soul is too powerful to fuse" and three more). Goes by the typing alone, so it holds
 * for every species and form from any mod or datapack. The Lab screen asks before it picks a Pokémon, and the server
 * asks again before every fusion (FusionSelection.soulless). Separating is never blocked.
 */
public final class FusionSouls {

    /** Nimmermore's Stellar typing (not the Tera type of the same name: a Stellar Tera doesn't count). */
    public static final String STELLAR_TYPE = "stellar";
    /** How many lines the language files have: message.nimm_chimera.soulless.1 to .5. */
    public static final int LINES = 5;

    private static volatile int lastLine;

    private FusionSouls() {
    }

    /** Why it doesn't work (language key): a random line, never the same twice in a row. */
    public static String refusal() {
        lastLine = nextLine(lastLine, ThreadLocalRandom.current());
        return "message.nimm_chimera.soulless." + lastLine;
    }

    /** A line from 1 to LINES that isn't the last one (0 = none yet). */
    static int nextLine(int last, RandomGenerator random) {
        int line = random.nextInt(last == 0 ? LINES : LINES - 1) + 1;
        return last != 0 && line >= last ? line + 1 : line;
    }

    /** If a Pokémon with these type ids has no soul to fuse. */
    public static boolean isSoullessTyping(List<String> typeIds) {
        for (String id : typeIds) {
            if (STELLAR_TYPE.equalsIgnoreCase(id)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isSoulless(Pokemon pokemon) {
        for (ElementalType type : pokemon.getTypes()) {
            if (STELLAR_TYPE.equalsIgnoreCase(type.getName())) {
                return true;
            }
        }
        return false;
    }
}
