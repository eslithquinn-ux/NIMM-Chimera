/*
 * NIMM Chimera - fusion particles in the fusion's colours. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.mixin;

import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.cobblemon.mod.common.client.particle.ParticleStorm;
import com.cobblemon.mod.common.client.render.SnowstormParticle;

import de.nimmerland.chimera.client.FusionParticles;
import de.nimmerland.chimera.client.FusionStorm;
import de.nimmerland.chimera.client.texture.GreyParticleSprites;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

/** A fusion's particle is drawn from the grey copy of its picture, tinted in the fusion's colours. */
@Mixin(value = SnowstormParticle.class, remap = false)
public abstract class SnowstormParticleMixin {

    @Shadow
    @Final
    private ParticleStorm storm;

    @Shadow
    @Final
    @Mutable
    private TextureAtlasSprite sprite;

    @Unique
    private FusionParticles.Colours chimera$colours;
    @Unique
    private ResourceLocation chimera$original;

    @Inject(method = "<init>(Lcom/cobblemon/mod/common/client/particle/ParticleStorm;"
            + "Lnet/minecraft/client/multiplayer/ClientLevel;DDDLnet/minecraft/world/phys/Vec3;"
            + "Lcom/bedrockk/molang/runtime/MoLangRuntime;Lcom/cobblemon/mod/common/client/render/MatrixWrapper;Z)V",
            at = @At("TAIL"))
    private void chimera$greySprite(CallbackInfo ci) {
        FusionParticles.Colours colours = ((FusionStorm) (Object) storm).chimera$fusionColours();
        if (colours == null || sprite == null) {
            return;
        }
        ResourceLocation original = sprite.contents().name();
        if (!(Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES)
                instanceof TextureAtlas atlas)) {
            return;
        }
        TextureAtlasSprite grey = atlas.getSprite(GreyParticleSprites.grey(original));
        if (grey == null || grey.contents().name().equals(MissingTextureAtlasSprite.getLocation())
                || GreyParticleSprites.average(original) == null) {
            return; // no grey copy (a picture from elsewhere): the particle keeps its colours
        }
        sprite = grey;
        chimera$colours = colours;
        chimera$original = original;
    }

    @ModifyVariable(method = "render", at = @At("STORE"), ordinal = 0)
    private Vector4f chimera$tint(Vector4f tint) {
        if (chimera$colours == null || tint == null) {
            return tint;
        }
        return FusionParticles.tint(chimera$colours, chimera$original, tint);
    }
}
