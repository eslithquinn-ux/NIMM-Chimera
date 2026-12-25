/*
 * NIMM Chimera - Project Fusion switch-over. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.compat.pf;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * An old mutation chamber's items (saved the vanilla way, "Items"; PF items in it load as their replacements). The
 * lower half becomes a barrel with all of them; anything past the barrel's 27 slots drops on top of it. An upper
 * half with nothing in it becomes air.
 */
public class PfChamberBlockEntity extends BlockEntity {

    private final NonNullList<ItemStack> items = NonNullList.withSize(64, ItemStack.EMPTY);

    public PfChamberBlockEntity(BlockPos pos, BlockState state) {
        super(PfMigration.CHAMBER_ENTITY.get(), pos, state);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ContainerHelper.loadAllItems(tag, items, registries);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            server.scheduleTick(worldPosition, getBlockState().getBlock(), 20);
        }
    }

    void convert() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        boolean empty = items.stream().allMatch(ItemStack::isEmpty);
        boolean lower = getBlockState().getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
        BlockPos pos = worldPosition;
        NonNullList<ItemStack> contents = NonNullList.create();
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                contents.add(stack.copy());
            }
        }
        items.clear();
        if (!lower && empty) {
            server.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            return;
        }
        server.setBlock(pos, Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        if (server.getBlockEntity(pos) instanceof BarrelBlockEntity barrel) {
            int slot = 0;
            for (ItemStack stack : contents) {
                if (slot < barrel.getContainerSize()) {
                    barrel.setItem(slot++, stack);
                } else {
                    Containers.dropItemStack(server, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, stack);
                }
            }
            barrel.setChanged();
        } else {
            for (ItemStack stack : contents) {
                Containers.dropItemStack(server, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, stack);
            }
        }
    }
}
