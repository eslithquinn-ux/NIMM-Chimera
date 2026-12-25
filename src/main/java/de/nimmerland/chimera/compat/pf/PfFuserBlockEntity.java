/*
 * NIMM Chimera - Project Fusion switch-over. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.compat.pf;

import de.nimmerland.chimera.Chimera;
import de.nimmerland.chimera.block.ChimeraLabBlock;
import de.nimmerland.chimera.block.ModBlocks;
import de.nimmerland.chimera.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * Reads an old Project Fusion fuser (its saved "Owner", "Head", "Body" and "Fusion" Pokémon) and switches it over:
 *
 *  1. Pokémon inside go to the owner's PC (works while they're offline). A finished fusion comes back alone (it
 *     already holds both parts) and is turned into a Chimera fusion; otherwise the head and body come back.
 *     Each one is removed from this block entity as soon as it is in the PC, so a crash halfway can't copy one.
 *     If the PC is full or the owner unknown, the machine stays as it is and tries again later: nothing is lost.
 *  2. The machine's blocks are removed and a Chimera Lab stands on the same spot, facing the same way. If it
 *     doesn't fit, a barrel with the Lab inside stands there instead.
 *
 * Runs once per machine, on a scheduled tick after its chunk loads: no world scan.
 */
public class PfFuserBlockEntity extends BlockEntity {

    private static final String[] SLOTS = {"Fusion", "Head", "Body"};
    private UUID owner;
    private final CompoundTag[] mons = new CompoundTag[SLOTS.length];

    public PfFuserBlockEntity(BlockPos pos, BlockState state) {
        super(PfMigration.FUSER_ENTITY.get(), pos, state);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        for (int i = 0; i < SLOTS.length; i++) {
            CompoundTag mon = tag.getCompound(SLOTS[i]);
            mons[i] = mon.isEmpty() ? null : mon;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        for (int i = 0; i < SLOTS.length; i++) {
            if (mons[i] != null) {
                tag.put(SLOTS[i], mons[i]);
            }
        }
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
        // A finished fusion already holds both parts: then the leftover head/body copies are not given out twice
        if (mons[0] != null) {
            mons[1] = null;
            mons[2] = null;
        }
        boolean any = mons[0] != null || mons[1] != null || mons[2] != null;
        if (any && owner == null) {
            Chimera.LOGGER.warn("Chimera: old Project Fusion fuser at {} holds Pokemon but has no owner; left as it is",
                    worldPosition);
            return;
        }
        for (int i = 0; i < SLOTS.length; i++) {
            if (mons[i] == null) {
                continue;
            }
            if (!PfMigration.giveToPc(server, owner, mons[i])) {
                Chimera.LOGGER.warn("Chimera: couldn't put a Pokemon from the old fuser at {} into {}'s PC (full?);"
                        + " trying again later", worldPosition, owner);
                setChanged();
                return;
            }
            mons[i] = null;
            setChanged();
        }
        Direction facing = getBlockState().getValue(PfFuserBlock.FACING);
        BlockPos core = worldPosition;
        // The whole old machine (its other parts sit within a few blocks of the anchor). Another fuser's anchor
        // is left alone: it converts itself.
        for (BlockPos pos : BlockPos.betweenClosed(core.offset(-4, -3, -4), core.offset(4, 3, 4))) {
            if (pos.equals(core) || !server.isLoaded(pos)) {
                continue;
            }
            BlockState state = server.getBlockState(pos);
            if (state.getBlock() instanceof PfFuserBlock && !state.getValue(PfFuserBlock.PART).anchor()) {
                server.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
        server.setBlock(core, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        placeLab(server, core, facing);
        if (owner != null && any) {
            ServerPlayer player = server.getServer().getPlayerList().getPlayer(owner);
            if (player != null) {
                player.sendSystemMessage(Component.translatable("message.nimm_chimera.pf_fuser_returned"));
            }
        }
        Chimera.LOGGER.info("Chimera: old Project Fusion fuser at {} is now a Chimera Lab", core);
    }

    private static void placeLab(ServerLevel level, BlockPos core, Direction facing) {
        BlockState lab = ModBlocks.CHIMERA_LAB.get().defaultBlockState().setValue(ChimeraLabBlock.FACING, facing);
        boolean fits = true;
        for (int part = 0; part < 6 && fits; part++) {
            BlockPos pos = ChimeraLabBlock.partPos(core, facing, part);
            fits = level.isLoaded(pos) && level.getBlockState(pos).canBeReplaced();
        }
        if (fits) {
            for (int part = 0; part < 6; part++) {
                level.setBlock(ChimeraLabBlock.partPos(core, facing, part), lab.setValue(ChimeraLabBlock.PART, part),
                        Block.UPDATE_ALL);
            }
            return;
        }
        level.setBlock(core, Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(core) instanceof BarrelBlockEntity barrel) {
            barrel.setItem(0, new ItemStack(ModItems.CHIMERA_LAB.get()));
        }
    }
}
