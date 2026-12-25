/*
 * NIMM Chimera - genetics layer. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.genetics;

import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.nbt.CompoundTag;

import java.util.random.RandomGenerator;

/** Server side: keeps a {@link ChimeraGenome} in the Pokémon's persistentData. */
public final class ChimeraGenomeStorage {

    private static final String SEED = "seed";
    private static final String RARITY = "rarity";

    private ChimeraGenomeStorage() {
    }


    public static ChimeraGenome read(Pokemon pokemon) {
        CompoundTag data = pokemon.getPersistentData();
        if (data == null || !data.contains(ChimeraGenome.KEY)) {
            return null;
        }
        CompoundTag tag = data.getCompound(ChimeraGenome.KEY);
        ChimeraGenome.Rarity rarity = ChimeraGenome.Rarity.byId(tag.getString(RARITY));
        return rarity == null ? null : new ChimeraGenome(tag.getLong(SEED), rarity);
    }

    public static void write(ChimeraGenome genome, Pokemon pokemon) {
        CompoundTag tag = new CompoundTag();
        tag.putLong(SEED, genome.seed());
        tag.putString(RARITY, genome.rarity().id());
        pokemon.getPersistentData().put(ChimeraGenome.KEY, tag);
    }

    /** The Pokémon's genome, creating one the first time (fusions made before genetics existed get one too). */
    public static ChimeraGenome ensure(Pokemon pokemon, RandomGenerator random) {
        ChimeraGenome genome = read(pokemon);
        if (genome == null) {
            genome = ChimeraGenome.random(random);
            write(genome, pokemon);
        }
        return genome;
    }

    public static void clear(Pokemon pokemon) {
        CompoundTag data = pokemon.getPersistentData();
        if (data != null) {
            data.remove(ChimeraGenome.KEY);
        }
    }

}
