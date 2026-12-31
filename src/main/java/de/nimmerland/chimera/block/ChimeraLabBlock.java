/*
 * NIMM Chimera - the Chimera Lab machine. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.block;

import com.mojang.serialization.MapCodec;
import de.nimmerland.chimera.fusion.FusionStation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Chimera Lab: a 3 wide x 2 tall machine placed as one block (like a bed or a door, the other five spots are
 * filled with invisible parts). Right-click any part to open the fusion screen; fusing here costs Poke dollars and
 * no injector.
 *
 * PART: 0..5 = (side + 1) + 3 * up, side -1 = left, 0 = centre, 1 = right (as seen from the front). Part 1 is the
 * core: it draws the whole machine and drops the item. Only the core has a block entity, an empty one with no ticking,
 * so the client can draw the floating crystal and its spinning rings (LabRenderer); a Lab costs the server nothing.
 */
public class ChimeraLabBlock extends HorizontalDirectionalBlock implements net.minecraft.world.level.block.EntityBlock {

    public static final MapCodec<ChimeraLabBlock> CODEC = simpleCodec(ChimeraLabBlock::new);
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 5);
    public static final int CORE = 1;

    private static final VoxelShape LOWER = Shapes.block();
    private static final VoxelShape UPPER = Block.box(0, 0, 2, 16, 14, 14);

    public ChimeraLabBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, CORE));
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == CORE ? new ChimeraLabBlockEntity(pos, state) : null;
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    /** Where a part sits, from the core. */
    public static BlockPos partPos(BlockPos core, Direction facing, int part) {
        int side = part % 3 - 1;
        int up = part / 3;
        return core.relative(facing.getClockWise(), side).above(up);
    }

    public static BlockPos corePos(BlockPos pos, BlockState state) {
        int part = state.getValue(PART);
        Direction facing = state.getValue(FACING);
        int side = part % 3 - 1;
        int up = part / 3;
        return pos.relative(facing.getClockWise(), -side).below(up);
    }

    /** Is the neighbour on this side another part of the same Lab? (Tells physics mods what belongs together.) */
    public static boolean joins(BlockGetter level, BlockPos pos, BlockState state, Direction side) {
        BlockState other = level.getBlockState(pos.relative(side));
        return other.is(state.getBlock()) && other.getValue(FACING) == state.getValue(FACING)
                && corePos(pos.relative(side), other).equals(corePos(pos, state));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        BlockPos core = context.getClickedPos();
        Level level = context.getLevel();
        for (int part = 0; part < 6; part++) {
            BlockPos pos = partPos(core, facing, part);
            if (pos.getY() >= level.getMaxBuildHeight() || !level.getBlockState(pos).canBeReplaced(context)
                    || !level.getWorldBorder().isWithinBounds(pos)) {
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level.isClientSide) {
            return;
        }
        Direction facing = state.getValue(FACING);
        for (int part = 0; part < 6; part++) {
            if (part != CORE) {
                level.setBlock(partPos(pos, facing, part), state.setValue(PART, part), Block.UPDATE_ALL);
            }
        }
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return true;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // Breaking a side or top part: the item still drops once (the loot table only drops it from the core)
        if (!level.isClientSide && state.getValue(PART) != CORE && !player.isCreative()) {
            BlockPos core = corePos(pos, state);
            BlockState coreState = level.getBlockState(core);
            if (coreState.is(this)) {
                Block.dropResources(coreState, level, core, null, player, player.getMainHandItem());
            } else {
                // A leftover from before 0.10.8, when a Physics Assembler tore Labs apart: give the Lab back
                Block.dropResources(state.setValue(PART, CORE), level, pos, null, player, player.getMainHandItem());
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        // moved = picked up and set down elsewhere (Create Aeronautics takes the parts one by one): nothing is broken,
        // so the other parts stay until it is their turn
        if (!moved && !state.is(newState.getBlock())) {
            // One part gone: the whole machine goes (the others drop nothing)
            BlockPos core = corePos(pos, state);
            Direction facing = state.getValue(FACING);
            for (int part = 0; part < 6; part++) {
                BlockPos other = partPos(core, facing, part);
                if (!other.equals(pos)) {
                    BlockState otherState = level.getBlockState(other);
                    if (otherState.is(this) && otherState.getValue(FACING) == facing
                            && otherState.getValue(PART) == part) {
                        level.setBlock(other, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                                Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            FusionStation.openLab(serverPlayer, corePos(pos, state));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(PART) >= 3 ? UPPER : LOWER;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state;
    }
}
