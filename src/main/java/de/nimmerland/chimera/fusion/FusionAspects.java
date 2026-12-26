/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.fusion;

import de.nimmerland.chimera.genetics.ChimeraGenome;
import de.nimmerland.chimera.genetics.ChimeraGenomeStorage;
import de.nimmerland.chimera.genetics.ChimeraOptions;
import de.nimmerland.chimera.genetics.FusionMode;

import de.nimmerland.chimera.FusionSafety;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.aspect.AspectProvider;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;

import java.util.HashSet;
import java.util.Set;

/**
 * Añade "aspects" a las fusiones. Un aspect es una etiqueta de texto del Pokémon (shiny, female, alolan...)
 * que Cobblemon calcula en el servidor, envía solo al cliente (entidad en el mundo, equipo, PC, combates)
 * y usa para elegir modelo y textura en los "resolvers" (assets/cobblemon/bedrock/pokemon/resolvers).
 *
 * Una fusión de cabeza Pikachu y cuerpo Charizard shiny lleva, además de los de Pikachu:
 *  - "fusionmon-fusion"
 *  - "fusionmon-body-charizard"      (la especie del cuerpo)
 *  - "fusionmon-bodyaspect-shiny"    (cada aspect del cuerpo, con prefijo para que no pinte shiny a la cabeza)
 *
 * Así el cliente sabe quién es el cuerpo sin depender de persistentData (que solo llega en envíos completos),
 * y un resource pack puede dar texturas propias a una combinación con una variación como
 * {"aspects": ["fusionmon-body-charizard"], "texture": ...} en el resolver de Pikachu.
 */
public final class FusionAspects implements AspectProvider {

    public static final String FUSION = "fusionmon-fusion";
    public static final String BODY_SPECIES_PREFIX = "fusionmon-body-";
    // Prefijo distinto (no "fusionmon-body-aspect-") para que ningún aspect de cuerpo se confunda con una especie
    public static final String BODY_ASPECT_PREFIX = "fusionmon-bodyaspect-";
    /** Chimera: a Head/Body (colour) fusion: the body's model in the head's colours, nothing grafted. */
    public static final String COLOUR_MODE = "chimera-mode-colour";
    /** Chimera: a Chimera Fusion (tier 2): the base's whole form, the donor's colours and features grown onto it. */
    public static final String MERGE_MODE = "chimera-mode-merge";

    /** A fusion's tier as its aspects show it (client and server): colour = Base, merge = Chimera, else Chaos. */
    public static FusionMode modeOf(java.util.Collection<String> aspects) {
        if (aspects.contains(COLOUR_MODE)) {
            return FusionMode.BASE;
        }
        return aspects.contains(MERGE_MODE) ? FusionMode.CHIMERA : FusionMode.CHAOS;
    }

    @Override
    public Set<String> provide(Pokemon pokemon) {
        // Cobblemon llama a esto cada vez que recalcula los aspects de cualquier Pokémon: tiene que ser barato.
        // isFusion ya comprueba que persistentData no sea null (lo es mientras se construye el Pokémon).
        try {
            if (!FusionData.isFusion(pokemon)) {
                return new HashSet<>();
            }
            FormData bodyForm = FusionData.bodyForm(pokemon);
            Set<String> aspects = fusionAspects(bodyForm == null ? null : bodyForm.getSpecies(),
                    FusionData.bodyAspects(pokemon));
            // Chimera: the genome travels to clients as aspects (read only here: created in FusionData.write)
            ChimeraGenome genome = ChimeraGenomeStorage.read(pokemon);
            if (genome != null) {
                genome.addAspects(aspects);
            }
            // MissingNo. corrupts the mon (Es): always Chaos, and clients draw it corrupted
            if (FusionCorruption.isCorrupted(pokemon)) {
                aspects.add(FusionCorruption.ASPECT);
                return aspects;
            }
            FusionMode mode = ChimeraOptions.mode(pokemon);
            if (mode == FusionMode.BASE) {
                aspects.add(COLOUR_MODE);
            } else if (mode == FusionMode.CHIMERA) {
                aspects.add(MERGE_MODE);
            }
            return aspects;
        } catch (RuntimeException e) {
            // Se calcula al cargar cualquier Pokémon: un fallo aquí impediría cargar el equipo o el PC. Sin estos
            // aspects la fusión solo se ve como su cabeza
            FusionSafety.failed("los aspects de una fusión", e);
            return new HashSet<>();
        }
    }

    /**
     * Los aspects que añade Chimera a una fusión con ese cuerpo. También los usa la vista previa de la pantalla
     * de fusión, para pintar una fusión que todavía no existe.
     */
    public static Set<String> fusionAspects(Species bodySpecies, Set<String> bodyAspects) {
        Set<String> aspects = new HashSet<>();
        aspects.add(FUSION);
        if (bodySpecies != null) {
            // Solo la ruta ("charizard", no "cobblemon:charizard"): es lo cómodo de escribir en un resource pack
            aspects.add(BODY_SPECIES_PREFIX + bodySpecies.getResourceIdentifier().getPath());
        }
        for (String aspect : bodyAspects) {
            aspects.add(BODY_ASPECT_PREFIX + aspect);
        }
        return aspects;
    }

    @Override
    public Set<String> provide(PokemonProperties properties) {
        // Las propiedades ("pikachu shiny=yes level=5") aún no pueden describir una fusión
        return new HashSet<>();
    }
}
