/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.fusion;

import java.util.Locale;

/** Las dos partes guardadas dentro de una fusión. */
public enum FusionPart {
    HEAD,
    BODY;

    /**
     * Id de una evolución de esta parte tal como la ve Cobblemon. Lleva la parte delante para que no choque
     * cuando cabeza y cuerpo son de la misma especie (Cobblemon identifica las evoluciones pendientes por id).
     */
    public String evolutionId(String originalId) {
        return "fusionmon_" + name().toLowerCase(Locale.ROOT) + "_" + originalId;
    }
}
