/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.client.mixin;

import de.nimmerland.chimera.FusionSafety;
import de.nimmerland.chimera.client.model.FusionCustomModels;
import de.nimmerland.chimera.client.texture.FusionTextures;
import com.cobblemon.mod.common.client.render.VaryingRenderableResolver;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cada especie tiene un VaryingRenderableResolver que elige la textura según los aspects del Pokémon.
 * Todo lo que pinta Pokémon pasa por aquí (mundo, hombro, combate, menús), así que cuando ha elegido la
 * textura de una fusión (la de su cabeza) la cambiamos por la recoloreada con los colores del cuerpo.
 * Si algo falla, se queda la textura que había elegido Cobblemon (FusionSafety).
 */
@Mixin(value = VaryingRenderableResolver.class, remap = false)
public abstract class VaryingRenderableResolverMixin {

    @Inject(method = "getTexture", at = @At("RETURN"), cancellable = true)
    private void chimera$fusionTexture(PosableState state, CallbackInfoReturnable<ResourceLocation> cir) {
        try {
            // Fusión hecha a mano en un resource pack: su textura ya es la buena, no se recolorea
            if (FusionCustomModels.isCustom((VaryingRenderableResolver) (Object) this, state.getCurrentAspects())) {
                return;
            }
            ResourceLocation original = cir.getReturnValue();
            ResourceLocation texture = FusionTextures.textureFor(original, state.getCurrentAspects());
            // MissingNo. corrupts the mon (Chimera): one cached corrupted copy per texture
            texture = FusionTextures.corruptedFor(texture, state.getCurrentAspects());
            if (texture != original) {
                cir.setReturnValue(texture);
            }
        } catch (RuntimeException e) {
            FusionSafety.failed("los colores de una fusión", e);
        }
    }
}
