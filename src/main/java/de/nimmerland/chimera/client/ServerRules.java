/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.client;

import de.nimmerland.chimera.FusionConfig;
import de.nimmerland.chimera.client.model.FusionGraft;

/**
 * Las opciones del servidor al que está conectado el jugador (llegan en FusionRulesPayload al entrar). En un servidor
 * manda el del servidor, no el config/fusionmon.json del propio juego (en un mundo de un jugador es el mismo archivo).
 *
 * El bonus de stats se guarda en FusionConfig (código común): lo usa también FusionStatProvider, que en el cliente
 * calcula los stats del resumen de Cobblemon.
 *
 * El modo colores forzado es la excepción: vale el del propio juego O el del servidor (los dos son interruptores de
 * emergencia; el del juego, para un jugador al que le falla el pintado en su modpack).
 */
public final class ServerRules {

    private ServerRules() {
    }

    public static int statBonusPercent() {
        return FusionConfig.statBonusPercent();
    }

    /** Al arrancar el cliente, sin servidor todavía: solo el archivo del propio juego. */
    static void init() {
        FusionGraft.setForcedColors(FusionConfig.forceColorsMode());
    }

    static void set(int bonusPercent, boolean serverForcesColors, int chaosBonusPercent) {
        FusionConfig.setSyncedStatBonusPercent(bonusPercent);
        FusionConfig.setSyncedChaosStatBonusPercent(chaosBonusPercent);
        FusionGraft.setForcedColors(FusionConfig.forceColorsMode() || serverForcesColors);
    }

    /** Al desconectarse: el siguiente servidor manda las suyas (uno sin Chimera actualizado no manda nada). */
    static void reset() {
        FusionConfig.setSyncedStatBonusPercent(null);
        FusionConfig.setSyncedChaosStatBonusPercent(null);
        FusionGraft.setForcedColors(FusionConfig.forceColorsMode());
    }
}
