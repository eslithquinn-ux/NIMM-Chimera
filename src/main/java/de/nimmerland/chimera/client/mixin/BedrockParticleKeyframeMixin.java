/*
 * NIMM Chimera - fusion particles in the fusion's colours. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockParticleKeyframe;

import de.nimmerland.chimera.client.FusionParticles;
import net.minecraft.world.entity.Entity;

/** A model animation spawns particles: if it is a fusion's, they take its colours (FusionParticles). */
@Mixin(value = BedrockParticleKeyframe.class, remap = false)
public abstract class BedrockParticleKeyframeMixin {

    @Inject(method = "run", at = @At("HEAD"))
    private void chimera$start(Entity entity, PosableState state, CallbackInfo ci) {
        FusionParticles.spawning(entity);
    }

    @Inject(method = "run", at = @At("RETURN"))
    private void chimera$end(Entity entity, PosableState state, CallbackInfo ci) {
        FusionParticles.spawning(null);
    }
}
