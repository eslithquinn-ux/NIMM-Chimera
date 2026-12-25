/*
 * NIMM Chimera - the Chimera Lab's core block entity. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Only the core part has one, and only so the client can draw the floating crystal and the spinning rings (see
 * LabRenderer). It stores nothing and never ticks: a Lab costs the server nothing while nobody uses it.
 */
public class ChimeraLabBlockEntity extends BlockEntity {

    public ChimeraLabBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.CHIMERA_LAB_ENTITY.get(), pos, state);
    }
}
