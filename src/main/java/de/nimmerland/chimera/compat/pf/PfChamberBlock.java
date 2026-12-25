/*
 * NIMM Chimera - Project Fusion switch-over. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.compat.pf;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * Stand-in for an old Project Fusion mutation chamber: on its first tick it becomes a barrel holding everything the
 * chamber held (PfChamberBlockEntity). Same block-state properties as PF's, so old chunks load cleanly.
 */
public class PfChamberBlock extends Block implements EntityBlock {

    public static final BooleanProperty PIPED = BooleanProperty.create("piped");

    public PfChamberBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,
                DoubleBlockHalf.LOWER).setValue(PIPED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.DOUBLE_BLOCK_HALF, PIPED);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PfChamberBlockEntity(pos, state);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof PfChamberBlockEntity chamber) {
            chamber.convert();
        }
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.scheduleTick(pos, this, 1);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }
}
