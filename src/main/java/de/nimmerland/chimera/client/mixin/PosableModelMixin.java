/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.client.mixin;

import de.nimmerland.chimera.FusionSafety;
import de.nimmerland.chimera.client.model.FusionGraft;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.RenderContext;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cabeza sobre cuerpo: antes de pintar el modelo del cuerpo se ocultan sus cabezas, y después se pinta la cabeza de la
 * otra especie en su sitio (ver FusionGraft). Pasa por aquí TODO Pokémon que se pinta, no solo las fusiones: si algo
 * falla, se devuelven las piezas a su sitio y se sigue (FusionSafety), en vez de tumbar el juego.
 */
@Mixin(value = PosableModel.class, remap = false)
public abstract class PosableModelMixin {

    @Inject(method = "render", at = @At("HEAD"))
    private void chimera$hideBodyHead(RenderContext context, PoseStack poseStack, VertexConsumer buffer,
                                        int light, int overlay, int color, CallbackInfo ci) {
        try {
            FusionGraft.beforeRender((PosableModel) (Object) this);
            // Chimera: MissingNo. corrupted fusions twitch a part now and then
            de.nimmerland.chimera.client.FusionGlitch.beforeModel((PosableModel) (Object) this);
        } catch (RuntimeException e) {
            de.nimmerland.chimera.client.FusionGlitch.restore();
            FusionGraft.recover();
            FusionSafety.failed("preparar la cabeza pegada", e);
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void chimera$renderGraftedHead(RenderContext context, PoseStack poseStack, VertexConsumer buffer,
                                             int light, int overlay, int color, CallbackInfo ci) {
        try {
            de.nimmerland.chimera.client.FusionGlitch.restore();
            FusionGraft.afterRender((PosableModel) (Object) this, poseStack, light, overlay, color);
        } catch (RuntimeException e) {
            de.nimmerland.chimera.client.FusionGlitch.restore();
            FusionGraft.recover();
            FusionSafety.failed("pintar la cabeza pegada", e);
        }
    }
}
