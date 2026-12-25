/*
 * NIMM Chimera - Project Fusion switch-over. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.compat.pf;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import java.util.Locale;

/**
 * Stand-in for an old Project Fusion fuser (its id is aliased here once PF is gone). It only exists for a moment: the
 * anchor part's block entity reads what was inside, gives it back and turns the machine into a Chimera Lab
 * (PfFuserBlockEntity). Same block-state properties as PF's fuser, so old chunks load without losing anything.
 */
public class PfFuserBlock extends HorizontalDirectionalBlock implements EntityBlock {

    /** PF's part names, same spelling (the 4 x 3 x 2 machine and its older 3 x 2 layout). */
    public enum Part implements StringRepresentable {
        CORE, BODY, HEAD, CORE_TOP, BODY_TOP, HEAD_TOP,
        HEAD_0F, HEAD_0B, HEAD_1F, HEAD_1B, HEAD_2F, HEAD_2B,
        CORE_0F, CORE_0B, CORE_1F, CORE_1B, CORE_2F, CORE_2B,
        CORE2_0F, CORE2_0B, CORE2_1F, CORE2_1B, CORE2_2F, CORE2_2B,
        BODY_0F, BODY_0B, BODY_1F, BODY_1B, BODY_2F, BODY_2B;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public boolean anchor() {
            return this == CORE_0F || this == CORE;
        }
    }

    public static final MapCodec<PfFuserBlock> CODEC = simpleCodec(PfFuserBlock::new);
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    public PfFuserBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, Part.CORE_0F)
                .setValue(ACTIVE, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, ACTIVE);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART).anchor() ? new PfFuserBlockEntity(pos, state) : null;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(PART).anchor() && level.getBlockEntity(pos) instanceof PfFuserBlockEntity fuser) {
            fuser.convert();
        }
    }

    /** A leftover side part whose anchor is gone (or in a chunk that converted earlier): just air. */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(PART).anchor()) {
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        } else {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }
}
