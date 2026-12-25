/*
 * NIMM Chimera - smooth text for the Chimera Lab screen. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.mixin;

import java.util.List;

import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Chimera's own fonts (the Lab screen's Marcellus) have thin strokes. Minecraft samples glyph sheets with "nearest",
 * so when the screen draws text slightly smaller than the sheet, thin lines (the bar of an E, the cross of a t) can
 * fall between screen pixels and vanish. Our font sheets get linear filtering instead. Only fonts in the nimm_chimera
 * namespace; runs only when a new glyph is added to a sheet (a handful of times per game), never per frame.
 */
@Mixin(FontSet.class)
public abstract class FontSetMixin {

    @Shadow
    @Final
    private ResourceLocation name;

    @Shadow
    @Final
    private List<FontTexture> textures;

    @Inject(method = "stitch", at = @At("RETURN"))
    private void nimm_chimera$smoothSheets(CallbackInfoReturnable<?> cir) {
        if ("nimm_chimera".equals(name.getNamespace()) && !textures.isEmpty()) {
            textures.get(textures.size() - 1).setFilter(true, false);
        }
    }
}
