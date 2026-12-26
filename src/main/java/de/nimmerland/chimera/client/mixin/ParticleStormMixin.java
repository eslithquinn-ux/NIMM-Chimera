/*
 * NIMM Chimera - fusion particles in the fusion's colours. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.cobblemon.mod.common.client.particle.ParticleStorm;

import de.nimmerland.chimera.client.FusionParticles;
import de.nimmerland.chimera.client.FusionStorm;

/** A particle effect made by a fusion's animation remembers the fusion's colours. */
@Mixin(value = ParticleStorm.class, remap = false)
public abstract class ParticleStormMixin implements FusionStorm {

    @Unique
    private FusionParticles.Colours chimera$colours;

    @Inject(method = "<init>(Lcom/cobblemon/mod/common/api/snowstorm/BedrockParticleOptions;"
            + "Lcom/cobblemon/mod/common/client/render/MatrixWrapper;"
            + "Lcom/cobblemon/mod/common/client/render/MatrixWrapper;"
            + "Lnet/minecraft/client/multiplayer/ClientLevel;Lkotlin/jvm/functions/Function0;"
            + "Lkotlin/jvm/functions/Function0;Lkotlin/jvm/functions/Function0;Lkotlin/jvm/functions/Function0;"
            + "Lkotlin/jvm/functions/Function0;Lkotlin/jvm/functions/Function0;"
            + "Lcom/bedrockk/molang/runtime/MoLangRuntime;Lnet/minecraft/world/entity/Entity;)V", at = @At("TAIL"))
    private void chimera$colours(CallbackInfo ci) {
        chimera$colours = FusionParticles.spawning();
    }

    @Override
    public FusionParticles.Colours chimera$fusionColours() {
        return chimera$colours;
    }
}
