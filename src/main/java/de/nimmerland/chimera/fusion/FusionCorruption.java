/*
 * NIMM Chimera - MissingNo. corrupts what it fuses with. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.fusion;

import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.api.types.ElementalTypes;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;

/**
 * Es (2026-12-26): "everytime any missing no version gets fused its always chaos fusion as well as it will be a
 * deranged version of the mon with glitch effects", "its like missingno corrupts the mon", for every mon "even newly
 * added ones that come from datapacks or mods".
 *
 * A fusion is corrupted when either part is a corruptor species (default: MissingNo., both ids, every look; more in
 * nimm_chimera.json, corruptorSpecies). Corrupted fusions are always Chaos Fusions. The rest only reads what every mon
 * has (texture, model, name), so it works with any species from any mod or datapack:
 * <ul>
 * <li>the aspect {@link #ASPECT} tells clients (worked out with the other fusion aspects, nothing extra is sent);</li>
 * <li>the name is scrambled once per fusion (from its genome seed, remembered in FusionFacts);</li>
 * <li>clients corrupt the texture once and cache it, twitch parts and drop glitch squares only while it is drawn, and
 * play their own fusion animation.</li>
 * </ul>
 */
public final class FusionCorruption {

    public static final String ASPECT = "chimera-corrupted";
    public static final List<String> DEFAULT_CORRUPTORS = List.of("missingno:missingno", "missingno:missingno_admin");
    private static final String GLITCH = "?#%&*";

    private static volatile Set<String> corruptors = Set.copyOf(DEFAULT_CORRUPTORS);

    private FusionCorruption() {
    }

    /** From nimm_chimera.json (server side; clients only see the aspect). */
    public static void configure(List<String> ids) {
        corruptors = ids == null ? Set.copyOf(DEFAULT_CORRUPTORS) : Set.copyOf(ids);
    }

    public static boolean isCorruptor(Species species) {
        return species != null && corruptors.contains(species.getResourceIdentifier().toString());
    }

    /** If fusing these two makes a corrupted fusion. */
    public static boolean corrupts(Pokemon head, Pokemon body) {
        return head != null && body != null && (isCorruptor(head.getSpecies()) || isCorruptor(body.getSpecies()));
    }

    /** If this fusion has a corruptor part (reads the saved part names only). */
    public static boolean isCorrupted(Pokemon fusion) {
        if (!FusionData.isFusion(fusion)) {
            return false;
        }
        Set<String> set = corruptors;
        String[] parts = FusionData.partSpeciesIds(fusion);
        return set.contains(parts[0]) || set.contains(parts[1])
                || parts[0].isEmpty() && isCorruptor(fusion.getSpecies());
    }

    /** The name with about a third of its letters glitched ("Missizard" -> "Mis#iz?rd"), the same for one seed. */
    public static String scramble(String name, long seed) {
        if (name == null || name.isEmpty()) {
            return name;
        }
        SplittableRandom random = new SplittableRandom(seed ^ 0x6D697373696E67L);
        char[] chars = name.toCharArray();
        int changed = 0;
        for (int i = 0; i < chars.length; i++) {
            if (chars[i] != ' ' && random.nextInt(100) < 30) {
                chars[i] = GLITCH.charAt(random.nextInt(GLITCH.length()));
                changed++;
            }
        }
        if (changed == 0) {
            chars[random.nextInt(chars.length)] = GLITCH.charAt(random.nextInt(GLITCH.length()));
        }
        return new String(chars);
    }

    /** Nimmermore's Glitch typing (registered through Lost Lore). */
    public static final String GLITCH_TYPE = "glitch";

    /**
     * Es (2026-12-26): "the fusion will always only be glitch too". A corrupted fusion is pure Glitch, whatever its
     * parts are or what was picked in the Lab; no extra types are added. Null if not corrupted, or if the Glitch
     * typing doesn't exist on this server (then the normal typing stays, nothing breaks).
     */
    public static List<ElementalType> types(Pokemon fusion) {
        return isCorrupted(fusion) ? glitchOnly() : null;
    }

    public static List<ElementalType> glitchOnly() {
        ElementalType glitch = ElementalTypes.get(GLITCH_TYPE);
        return glitch == null ? null : List.of(glitch);
    }
}
