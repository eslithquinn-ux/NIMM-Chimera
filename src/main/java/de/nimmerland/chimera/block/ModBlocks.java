/*
 * NIMM Chimera - block registry. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.block;

import de.nimmerland.chimera.Chimera;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Chimera.MOD_ID);

    public static final DeferredBlock<ChimeraLabBlock> CHIMERA_LAB = BLOCKS.register("chimera_lab",
            () -> new ChimeraLabBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SNOW)
                    .strength(5.0F, 1200.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(ChimeraLabBlock.PART) == ChimeraLabBlock.CORE ? 9 : 0)
                    .pushReaction(PushReaction.BLOCK)));

    private ModBlocks() {
    }

    public static void initialize(IEventBus modBus) {
        BLOCKS.register(modBus);
    }
}
