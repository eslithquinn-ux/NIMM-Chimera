/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.client.mixin;

import de.nimmerland.chimera.fusion.FusionBodyForm;
import com.cobblemon.mod.common.api.riding.RidingProperties;
import com.cobblemon.mod.common.client.net.pokemon.update.ClientboundSeatAssignmentPacketHandler;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.FormData;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** El servidor dice en qué asiento va cada jinete: el cliente busca ese asiento en la montura del cuerpo. */
@Mixin(value = ClientboundSeatAssignmentPacketHandler.class, remap = false)
public abstract class ClientboundSeatAssignmentPacketHandlerMixin {

    @WrapOperation(method = "handle", at = @At(value = "INVOKE",
            target = "Lcom/cobblemon/mod/common/pokemon/FormData;getRiding()Lcom/cobblemon/mod/common/api/riding/RidingProperties;"))
    private RidingProperties chimera$bodyRiding(FormData form, Operation<RidingProperties> original,
                                                  @Local PokemonEntity vehicle) {
        return FusionBodyForm.riding(FusionBodyForm.of(vehicle), original.call(form));
    }
}
