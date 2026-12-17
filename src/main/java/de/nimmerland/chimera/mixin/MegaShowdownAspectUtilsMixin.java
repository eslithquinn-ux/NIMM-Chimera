/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.mixin;

import de.nimmerland.chimera.FusionSafety;
import de.nimmerland.chimera.fusion.FusionData;
import de.nimmerland.chimera.fusion.FusionMegas;
import de.nimmerland.chimera.fusion.FusionUltra;
import com.cobblemon.mod.common.api.moves.MoveTemplate;
import com.cobblemon.mod.common.api.pokemon.moves.Learnset;
import com.cobblemon.mod.common.api.pokemon.moves.LearnsetQuery;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mega Showdown (mod opcional) trae su propia copia de Pokemon.updateMovesOnFormChange para megaevolucionar y otros
 * cambios de forma, así que PokemonMixin no la cubre: borraba de una fusión todos los recordables que la forma nueva
 * de la cabeza no aprende (casi todos los del cuerpo) y, al borrarlos de uno en uno, echaba al jugador del servidor
 * (ver BenchedMovesUpdatePacketMixin). Igual que en PokemonMixin: en una fusión todo cuenta como aprendible.
 *
 * @Pseudo: si Mega Showdown no está instalado, este mixin se salta sin error. require = 0: si una versión suya cambia
 * el método, tampoco se rompe el juego (solo se pierde esta protección; el kick ya lo evita la copia del paquete).
 */
@Pseudo
@Mixin(targets = "com.github.yajatkaul.mega_showdown.utils.AspectUtils", remap = false)
public abstract class MegaShowdownAspectUtilsMixin {

    /** El método de Mega Showdown es static, así que el nuestro también; el Pokémon llega como su argumento. */
    @WrapOperation(method = "updateMovesOnFormChange", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/cobblemon/mod/common/api/pokemon/moves/LearnsetQuery;canLearn(Lcom/cobblemon/mod/common/api/moves/MoveTemplate;Lcom/cobblemon/mod/common/api/pokemon/moves/Learnset;)Z"))
    private static boolean chimera$keepFusionMoves(LearnsetQuery query, MoveTemplate move, Learnset learnset,
                                                     Operation<Boolean> original,
                                                     @Local(argsOnly = true) Pokemon pokemon) {
        if (FusionData.isFusion(pokemon)) {
            return true;
        }
        return original.call(query, move, learnset);
    }

    /**
     * Al empezar y al acabar un combate (y otras veces) Mega Showdown deshace lo que no debe seguir: la mega de fuera
     * de combate pasa por unmegaEvolve (MegaShowdownMegaGimmickMixin), pero la Ultraexplosión y las megas hechas en
     * combate las deshace con sus datos guardados, que las del cuerpo no tienen. Aquí se quitan las del cuerpo
     * (FusionUltra, FusionMegas.revertBattleBody).
     */
    @Inject(method = "revertPokemonsIfRequired(Lcom/cobblemon/mod/common/pokemon/Pokemon;Z)V", require = 0,
            at = @At("HEAD"))
    private static void chimera$revertBodyUltra(Pokemon pokemon, boolean battle, CallbackInfo ci) {
        try {
            FusionMegas.revertBattle(pokemon);
            FusionUltra.revertBodyForBattle(pokemon);
        } catch (RuntimeException | LinkageError e) {
            FusionSafety.failed("Ultraexplosión del cuerpo (al deshacer formas)", e);
        }
    }
}
