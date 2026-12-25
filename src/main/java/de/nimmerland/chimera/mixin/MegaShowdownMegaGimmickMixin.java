/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.mixin;

import de.nimmerland.chimera.FusionSafety;
import de.nimmerland.chimera.Chimera;
import de.nimmerland.chimera.fusion.FusionMegas;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.pokemon.Pokemon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mega de fuera de combate del cuerpo de una fusión (ver FusionMegas). Mega Showdown solo mira la especie visible,
 * la cabeza; aquí:
 * - canMega: si él dice que no, vale también si la mega que toca es la del cuerpo (FusionMegas.canMegaBody, con sus
 *   mismas condiciones: Mega Aro y ninguna otra mega). Al final del método y no en su comparación de especie: con
 *   Rayquaza de cabeza decide por Ascenso Draco y nunca llegaba a mirar la piedra (y el cuerpo).
 * - megaEvolve: si la mega que toca es la del cuerpo (primero la piedra, luego Rayquaza), megaevolucionamos el cuerpo
 *   en vez de la cabeza.
 * - unmegaEvolve: por donde pasa toda mega que se deshace (empezar un combate, quitar la piedra, volver a pulsar):
 *   quitamos la del cuerpo y Mega Showdown sigue con lo suyo.
 * canMega solo se usa fuera de combate (la rueda de interacción); en combate decide Showdown, así que esto no ofrece
 * megas a mitad de combate. @Pseudo + require = 0: sin Mega Showdown, o si una versión suya cambia, no se aplica y
 * el cuerpo simplemente no megaevoluciona.
 */
@Pseudo
@Mixin(targets = "com.github.yajatkaul.mega_showdown.gimmick.MegaGimmick", remap = false)
public abstract class MegaShowdownMegaGimmickMixin {

    /** Una vez por partida, para ver en el log que el enganche está puesto. */
    @Unique
    private static boolean chimera$announced;

    @Inject(method = "canMega", require = 0, at = @At("RETURN"), cancellable = true)
    private static void chimera$bodyCanMega(Pokemon pokemon, CallbackInfoReturnable<Boolean> cir) {
        if (!chimera$announced) {
            chimera$announced = true;
            Chimera.LOGGER.info("Chimera: megas del cuerpo de las fusiones enganchadas a Mega Showdown");
        }
        if (cir.getReturnValueZ()) {
            return;
        }
        try {
            if (FusionMegas.canMegaBody(pokemon)) {
                cir.setReturnValue(true);
            }
        } catch (RuntimeException | LinkageError e) {
            FusionSafety.failed("mega del cuerpo (canMega)", e);
        }
    }

    @Inject(method = "megaEvolve", require = 0, at = @At("HEAD"), cancellable = true)
    private static void chimera$megaEvolveBody(Pokemon pokemon, CallbackInfo ci) {
        try {
            if (FusionMegas.megaEvolveBody(pokemon)) {
                ci.cancel();
            }
        } catch (RuntimeException | LinkageError e) {
            FusionSafety.failed("mega del cuerpo (megaEvolve)", e);
        }
    }

    /** Chimera: after Mega Showdown mega evolved the head, the body follows if it has a mega (Es: both parts). */
    @Inject(method = "megaEvolve", require = 0, at = @At("RETURN"))
    private static void chimera$bodyFollowsHead(Pokemon pokemon, CallbackInfo ci) {
        try {
            FusionMegas.afterHeadMega(pokemon);
        } catch (RuntimeException | LinkageError e) {
            FusionSafety.failed("mega del cuerpo tras la cabeza", e);
        }
    }

    /**
     * En combate (Showdown ya ha cambiado la fusión a su especie en mega, ver FusionShowdownMegas): si la mega es la
     * del cuerpo, la ponemos en el cuerpo; si no, Mega Showdown megaevoluciona la cabeza como siempre.
     */
    @Inject(method = "megaEvolveInBattle", require = 0, at = @At("HEAD"), cancellable = true)
    private static void chimera$megaEvolveBodyInBattle(Pokemon pokemon, BattlePokemon battlePokemon,
                                                         CallbackInfo ci) {
        try {
            if (FusionMegas.megaEvolveBodyInBattle(pokemon, battlePokemon)) {
                ci.cancel();
            }
        } catch (RuntimeException | LinkageError e) {
            FusionSafety.failed("mega del cuerpo (megaEvolveInBattle)", e);
        }
    }

    /** Al acabar megaEvolveInBattle (la mega de la cabeza, de Mega Showdown): la habilidad de su forma mega. */
    @Inject(method = "megaEvolveInBattle", require = 0, at = @At("RETURN"))
    private static void chimera$headMegaAbilityInBattle(Pokemon pokemon, BattlePokemon battlePokemon,
                                                          CallbackInfo ci) {
        try {
            FusionMegas.afterHeadMegaInBattle(pokemon);
        } catch (RuntimeException | LinkageError e) {
            FusionSafety.failed("habilidad de la mega de la cabeza en combate", e);
        }
    }

    @Inject(method = "unmegaEvolve", require = 0, at = @At("HEAD"))
    private static void chimera$unmegaEvolveBody(Pokemon pokemon, CallbackInfo ci) {
        try {
            FusionMegas.revertBody(pokemon);
        } catch (RuntimeException | LinkageError e) {
            FusionSafety.failed("mega del cuerpo (unmegaEvolve)", e);
        }
    }
}
