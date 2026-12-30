/*
 * NIMM Chimera - client mixin. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.mixin;

import com.cobblemon.mod.common.client.entity.PokemonClientDelegate;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import de.nimmerland.chimera.FusionSafety;
import de.nimmerland.chimera.client.model.FusionGraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/** A fusion cries: the donor's mouth opens too (FusionGraft.alsoPlay). Only when a cry really starts. */
@Mixin(value = PokemonClientDelegate.class, remap = false)
public abstract class PokemonClientDelegateMixin {

    @Inject(method = "cry", at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
            target = "Lcom/cobblemon/mod/common/client/entity/PokemonClientDelegate;cryAnimation:Lcom/cobblemon/mod/common/client/render/models/blockbench/animation/ActiveAnimation;"))
    private void chimera$donorToo(CallbackInfo ci) {
        try {
            FusionGraft.alsoPlay((PosableState) (Object) this, Set.of("cry"));
        } catch (RuntimeException e) {
            FusionSafety.failed("the donor's part of a cry", e);
        }
    }
}
