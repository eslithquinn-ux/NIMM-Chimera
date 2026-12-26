/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.client.mixin;

import de.nimmerland.chimera.fusion.FusionBodyForm;
import com.cobblemon.mod.common.client.render.pokemon.PokemonRenderer;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.FormData;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Cobblemon pinta cada Pokémon a la escala de su especie (form.baseScale: Charizard 1, Lucario 0,65...). Una
 * fusión es la especie de la cabeza, pero tiene el tamaño del cuerpo (como su caja de colisión, ver
 * PokemonEntityMixin): sin esto, con cabeza Charizard el modelo de Lucario salía enorme y al revés, diminuto.
 *
 * scale(PokemonEntity, ...) es el método de Cobblemon (el de Minecraft, con LivingEntity, solo lo llama): se
 * llama igual en desarrollo y en el juego publicado.
 */
@Mixin(value = PokemonRenderer.class, remap = false)
public abstract class PokemonRendererMixin {

    @ModifyExpressionValue(method = "scale", at = @At(value = "INVOKE",
            target = "Lcom/cobblemon/mod/common/pokemon/FormData;getBaseScale()F"))
    private float chimera$bodyScale(float scale, PokemonEntity entity, PoseStack poseStack, float partialTick) {
        FormData body = FusionBodyForm.of(entity);
        return body == null ? scale : body.getBaseScale();
    }

    /** Chimera: MissingNo. corrupted fusions jump and drop glitch squares while they are drawn. */
    @org.spongepowered.asm.mixin.injection.Inject(method = "scale(Lcom/cobblemon/mod/common/entity/pokemon/PokemonEntity;Lcom/mojang/blaze3d/vertex/PoseStack;F)V", at = @At("TAIL"))
    private void chimera$glitch(PokemonEntity entity, PoseStack poseStack, float partialTick,
                                org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        try {
            de.nimmerland.chimera.client.FusionGlitch.entity(entity, poseStack);
        } catch (RuntimeException e) {
            de.nimmerland.chimera.FusionSafety.failed("MissingNo. glitch", e);
        }
    }
}
