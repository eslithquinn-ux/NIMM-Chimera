/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.client.mixin;

import de.nimmerland.chimera.FusionSafety;
import de.nimmerland.chimera.client.SummaryTooltip;
import com.cobblemon.mod.common.client.gui.summary.Summary;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pantalla de resumen de Cobblemon: pinta al final los tooltips de Chimera, por delante de sus paneles (ver
 * SummaryTooltip). render es un método de Minecraft: con remap = false ponemos también su nombre del juego publicado.
 */
@Mixin(value = Summary.class, remap = false)
public abstract class SummaryMixin {

    @Inject(method = "render", at = @At("TAIL"))
    private void chimera$renderTooltip(GuiGraphics graphics, int mouseX, int mouseY, float partialTick,
                                         CallbackInfo ci) {
        try {
            SummaryTooltip.render(graphics);
        } catch (RuntimeException e) {
            FusionSafety.failed("el tooltip del resumen", e);
        }
    }
}
