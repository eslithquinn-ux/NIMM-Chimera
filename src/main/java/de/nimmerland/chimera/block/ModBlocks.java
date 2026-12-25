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
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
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

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Chimera.MOD_ID);

    /** Core part only: the client draws the crystal and rings from it. No data, no ticking. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ChimeraLabBlockEntity>> CHIMERA_LAB_ENTITY =
            BLOCK_ENTITIES.register("chimera_lab",
                    () -> BlockEntityType.Builder.of(ChimeraLabBlockEntity::new, CHIMERA_LAB.get()).build(null));

    private ModBlocks() {
    }

    public static void initialize(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
    }
}
