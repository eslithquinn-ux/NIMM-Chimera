/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.fusion;

import com.cobblemon.mod.common.api.pokemon.stats.Stat;
import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.pokemon.FormData;
import de.nimmerland.chimera.genetics.FusionMode;

import java.util.List;

/**
 * Fórmulas de fusión, basadas en las de Pokémon Infinite Fusion.
 * No guarda nada: todo se calcula a partir de la forma de la cabeza y la del cuerpo.
 */
public final class FusionCalculator {

    private FusionCalculator() {
    }

    /** El stat base más alto de los juegos (Blissey, PS): con el bonus, ninguno pasa de aquí. */
    private static final int MAX_BASE_STAT = 255;

    /**
     * La cabeza pesa 2/3 en PS, Ataque Especial y Defensa Especial;
     * el cuerpo pesa 2/3 en Ataque, Defensa y Velocidad.
     *
     * @param bonusPercent % extra que pone el servidor (FusionConfig; en el cliente, el que ha recibido del servidor).
     *                     Se aplica a cada stat por igual: la fusión crece sin cambiar de forma
     */
    public static int baseStat(FormData head, FormData body, Stat stat, int bonusPercent) {
        int headValue = head.getBaseStats().getOrDefault(stat, 0);
        int bodyValue = body.getBaseStats().getOrDefault(stat, 0);

        boolean headWeighted = stat == Stats.HP || stat == Stats.SPECIAL_ATTACK || stat == Stats.SPECIAL_DEFENCE;
        int base = headWeighted
                ? (2 * headValue + bodyValue) / 3
                : (2 * bodyValue + headValue) / 3;
        if (bonusPercent <= 0) {
            return base;
        }
        return Math.min(MAX_BASE_STAT, Math.round(base * (100 + bonusPercent) / 100f));
    }

    /** Chimera: the same for one tier. A Base Fusion rounds like Project Fusion did (BaseFusion). */
    public static int baseStat(FormData head, FormData body, Stat stat, int bonusPercent, FusionMode mode) {
        if (mode != FusionMode.BASE) {
            return baseStat(head, body, stat, bonusPercent);
        }
        int headValue = head.getBaseStats().getOrDefault(stat, 0);
        int bodyValue = body.getBaseStats().getOrDefault(stat, 0);
        boolean headWeighted = stat == Stats.HP || stat == Stats.SPECIAL_ATTACK || stat == Stats.SPECIAL_DEFENCE;
        int base = headWeighted ? BaseFusion.baseStat(headValue, bodyValue) : BaseFusion.baseStat(bodyValue, headValue);
        return bonusPercent <= 0 ? base
                : Math.min(MAX_BASE_STAT, Math.round(base * (100 + bonusPercent) / 100f));
    }

    public static List<ElementalType> types(FormData head, FormData body, FusionMode mode) {
        return mode != FusionMode.BASE ? types(head, body) : BaseFusion.types(head.getPrimaryType(),
                head.getSecondaryType(), body.getPrimaryType(), body.getSecondaryType());
    }

    public static String name(String headName, String bodyName, FusionMode mode) {
        return mode == FusionMode.BASE ? BaseFusion.name(headName, bodyName) : name(headName, bodyName);
    }

    /**
     * Tipo 1: el primario de la cabeza.
     * Tipo 2: el secundario del cuerpo (o su primario si no tiene). Si coincide con el tipo 1,
     * se usa el primario del cuerpo; si también coincide, la fusión es de un solo tipo.
     */
    public static List<ElementalType> types(FormData head, FormData body) {
        ElementalType primary = head.getPrimaryType();
        ElementalType secondary = body.getSecondaryType() != null ? body.getSecondaryType() : body.getPrimaryType();

        if (secondary == primary) {
            secondary = body.getPrimaryType();
        }

        return secondary == primary ? List.of(primary) : List.of(primary, secondary);
    }

    /**
     * Chimera: extra types a part's form carries beyond its normal two (Nimmermore adds Soul as a third type to
     * Soulbond mons, and other exclusive typings work the same way) stay on the fusion, whichever part they come
     * from and whatever typing was picked: an exclusive typing always comes with the Pokémon.
     */
    public static List<ElementalType> withExtraTypes(List<ElementalType> base, FormData head, FormData body) {
        List<ElementalType> result = null;
        for (FormData form : new FormData[]{head, body}) {
            int index = 0;
            for (ElementalType type : form.getTypes()) {
                if (index++ >= 2 && type != null && !base.contains(type)
                        && (result == null || !result.contains(type))) {
                    if (result == null) {
                        result = new java.util.ArrayList<>(base);
                    }
                    result.add(type);
                }
            }
        }
        return result == null ? base : List.copyOf(result);
    }

    /**
     * Primera mitad del nombre de la cabeza + segunda mitad del del cuerpo.
     * Bulbasaur + Charmander → Bulba + mander → Bulbamander
     */
    public static String name(String headName, String bodyName) {
        String prefix = headName.substring(0, (headName.length() + 1) / 2);
        String suffix = bodyName.substring(bodyName.length() / 2).toLowerCase();

        // Evita letras dobles en la unión: Pika + achu → Pikachu, no Pikaachu
        if (!suffix.isEmpty() && Character.toLowerCase(prefix.charAt(prefix.length() - 1)) == suffix.charAt(0)) {
            suffix = suffix.substring(1);
        }

        return prefix + suffix;
    }
}
