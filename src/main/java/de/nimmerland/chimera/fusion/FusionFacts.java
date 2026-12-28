/*
 * NIMM Chimera - remembered answers about each fusion. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.fusion;

import java.util.List;
import java.util.concurrent.ConcurrentMap;

import com.cobblemon.mod.common.api.pokemon.evolution.Evolution;
import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.google.common.collect.MapMaker;
import de.nimmerland.chimera.genetics.ChimeraOptions;

/**
 * Es (2026-12-25): "as low server ticks as possible", work only when something happens to a fusion.
 *
 * Cobblemon keeps asking every Pokémon for its types, name, stats and evolutions (evolutions once a second for every
 * party member). For a fusion the answers are worked out ONCE and remembered here; until the fusion changes they are
 * handed back without any work. A fusion "changes" when its saved data does: fusing, re-fusing, a part evolving, a
 * mega/item/Soulbond layer, new options. That is noticed by comparing a few object references (the saved tags are
 * replaced on every such change), so checking costs a handful of pointer compares. Normal Pokémon never get an entry:
 * one map lookup tells them apart (FusionData.isFusion).
 *
 * Keys are held weakly and by identity: a Pokémon that is unloaded drops out by itself.
 */
public final class FusionFacts {

    private static final ConcurrentMap<Pokemon, Entry> CACHE = new MapMaker().weakKeys().makeMap();

    private FusionFacts() {
    }

    /** What a fusion's answers were worked out from (references only), plus the answers, filled in when first asked. */
    private static final class Entry {
        final Object[] signature;
        volatile boolean partsKnown;
        volatile FormData head;
        volatile FormData activeHead;
        volatile FormData body;
        volatile List<ElementalType> types;
        volatile String name;
        volatile List<Evolution> evolutions;

        Entry(Object[] signature) {
            this.signature = signature;
        }

        void parts(Pokemon pokemon) {
            if (!partsKnown) {
                head = FusionData.headForm(pokemon);
                activeHead = FusionData.activeHeadForm(pokemon);
                body = FusionData.bodyForm(pokemon);
                partsKnown = true;
            }
        }
    }

    /** The entry for a fusion (made again if the fusion changed), or null for a normal Pokémon. */
    private static Entry entry(Pokemon pokemon) {
        if (!FusionData.isFusion(pokemon)) {
            return null;
        }
        Entry entry = CACHE.get(pokemon);
        if (entry != null && FusionData.sameSignature(pokemon, ChimeraOptions.KEY, entry.signature)) {
            return entry;
        }
        entry = new Entry(FusionData.signature(pokemon, ChimeraOptions.KEY));
        CACHE.put(pokemon, entry);
        return entry;
    }

    /** The head form as it is now (see FusionData.activeHeadForm), or null if not a fusion. */
    public static FormData activeHead(Pokemon pokemon) {
        Entry entry = entry(pokemon);
        if (entry == null) {
            return null;
        }
        entry.parts(pokemon);
        return entry.activeHead;
    }

    public static FormData head(Pokemon pokemon) {
        Entry entry = entry(pokemon);
        if (entry == null) {
            return null;
        }
        entry.parts(pokemon);
        return entry.head;
    }

    public static FormData body(Pokemon pokemon) {
        Entry entry = entry(pokemon);
        if (entry == null) {
            return null;
        }
        entry.parts(pokemon);
        return entry.body;
    }

    /** The fusion's typing (picked in the Lab, or calculated, plus extra types), or null if not a fusion. */
    public static List<ElementalType> types(Pokemon pokemon) {
        Entry entry = entry(pokemon);
        if (entry == null) {
            return null;
        }
        List<ElementalType> types = entry.types;
        if (types == null) {
            entry.parts(pokemon);
            if (entry.activeHead == null || entry.body == null) {
                return null;
            }
            List<ElementalType> custom = ChimeraOptions.customTypes(pokemon);
            List<ElementalType> corrupted = FusionCorruption.types(pokemon);
            types = corrupted != null ? corrupted : List.copyOf(FusionCalculator.withExtraTypes(custom != null ? custom
                    : FusionCalculator.types(entry.activeHead, entry.body, ChimeraOptions.mode(pokemon)), entry.activeHead, entry.body));
            entry.types = types;
        }
        return types;
    }

    /** The fusion's own name ("Nidoander"), or null if not a fusion. */
    public static String name(Pokemon pokemon) {
        Entry entry = entry(pokemon);
        if (entry == null) {
            return null;
        }
        String name = entry.name;
        if (name == null) {
            entry.parts(pokemon);
            if (entry.head == null || entry.body == null) {
                return null;
            }
            name = FusionCalculator.name(entry.head.getSpecies().getName(), entry.body.getSpecies().getName(),
                    ChimeraOptions.mode(pokemon));
            if (FusionCorruption.isCorrupted(pokemon)) {
                // MissingNo. scrambles the name, the same way every time for this fusion
                de.nimmerland.chimera.genetics.ChimeraGenome genome =
                        de.nimmerland.chimera.genetics.ChimeraGenomeStorage.read(pokemon);
                name = FusionCorruption.scramble(name, genome != null ? genome.seed()
                        : pokemon.getUuid().getMostSignificantBits());
            }
            entry.name = name;
        }
        return name;
    }

    /** Both parts' evolutions (see FusionEvolutions), or null if not a fusion. */
    public static List<Evolution> evolutions(Pokemon pokemon) {
        Entry entry = entry(pokemon);
        if (entry == null) {
            return null;
        }
        List<Evolution> evolutions = entry.evolutions;
        if (evolutions == null) {
            evolutions = FusionEvolutions.evolutionsOf(pokemon);
            if (evolutions == null) {
                return null;
            }
            evolutions = List.copyOf(evolutions);
            entry.evolutions = evolutions;
        }
        return evolutions;
    }

    /** Species changed (datapack reload, new server): work everything out again. */
    public static void clear() {
        CACHE.clear();
    }
}
