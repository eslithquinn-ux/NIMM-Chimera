/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.fusion;

import com.cobblemon.mod.common.api.pokemon.evolution.Evolution;

/**
 * Marca las evoluciones de una fusión: envuelven una evolución de la cabeza o del cuerpo guardados.
 * Cobblemon las trata como cualquier otra (las comprueba, las muestra en su menú...), pero al aceptarlas
 * evolucionan esa parte en vez de cambiar la especie del Pokémon visible.
 */
public interface FusionPartEvolution extends Evolution {

    FusionPart part();

    /** La evolución original de la especie de esa parte. */
    Evolution original();
}
