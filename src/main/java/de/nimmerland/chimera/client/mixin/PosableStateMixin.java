/*
 * NIMM Chimera - client mixin. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.mixin;

import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import de.nimmerland.chimera.FusionSafety;
import de.nimmerland.chimera.client.model.FusionGraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/** A fusion starts an attack, recoil, faint...: the donor's parts join in (FusionGraft.alsoPlay). */
@Mixin(value = PosableState.class, remap = false)
public abstract class PosableStateMixin {

    @Inject(method = "addFirstAnimation", at = @At("TAIL"))
    private void chimera$donorToo(Set<String> animation, CallbackInfo ci) {
        try {
            FusionGraft.alsoPlay((PosableState) (Object) this, animation);
        } catch (RuntimeException e) {
            FusionSafety.failed("the donor's part of an animation", e);
        }
    }
}
