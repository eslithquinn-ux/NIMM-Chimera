/*
 * NIMM Chimera - gives converted Project Fusion fusions back what they lost. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.compat.pf;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokemon.experience.SidemodExperienceSource;
import com.cobblemon.mod.common.api.storage.party.PlayerPartyStore;
import com.cobblemon.mod.common.api.storage.pc.PCPosition;
import com.cobblemon.mod.common.api.storage.pc.PCStore;
import com.cobblemon.mod.common.pokemon.Pokemon;
import de.nimmerland.chimera.Chimera;
import de.nimmerland.chimera.fusion.BaseFusion;
import de.nimmerland.chimera.fusion.FusionData;
import de.nimmerland.chimera.fusion.FusionPart;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.PushbackInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * Chimera 0.7 to 0.9 converted Project Fusion fusions with the head's ability and nature, average IVs and EVs, and without
 * the item the head held. Only a backup from before knows the real values.
 *
 * If the server folder has a folder whose name starts with "old-pokemon" (the world's "pokemon" folder from that
 * backup), its Project Fusion fusions are read once after the start, beside the running server. When a player joins,
 * each of their fusions found in there (same id) is converted again from the backup with the current rules, and keeps
 * what happened since: experience, training, moves, held item, name. Each fusion once (saved with the world), and the
 * replaced state is kept in "old-pokemon.../replaced".
 *
 * An old fusion that was replaced since (separated, fused anew, or a part evolved) can't be repaired. Its owner in the
 * backup gets a copy of it into the PC instead (Es, 2026-12-28), as long as at least one of its two Pokémon is still
 * with them, and the item its head held. The copy is a fusion like any other and can be separated too (Es's choice), so
 * it and its parts have ids of their own; it holds no items, those are with the player already. Fusions of which nothing
 * is left (released, traded) are only written to the log.
 *
 * Without such a folder nothing here runs. Nothing is ever read from it while playing.
 */
public final class PfRestore {

    private static final String FOLDER = "old-pokemon";
    private static final SidemodExperienceSource SOURCE = new SidemodExperienceSource(Chimera.MOD_ID);

    private static Path folder;
    private static CompletableFuture<Backup> backup;

    /** The backup's PF fusions by their id, and which ones each player had. */
    private record Backup(Map<UUID, CompoundTag> fusions, Map<UUID, Set<UUID>> owners) {
    }

    /** One player's login: what is still to do, and what was done for the message at the end. */
    private static final class Run {
        final ArrayDeque<UUID> repairs = new ArrayDeque<>();
        /** Old fusions with this player whose parts are no longer the ones of the backup. */
        final Set<UUID> changed = new HashSet<>();
        /** Null until the repairs are done. */
        ArrayDeque<UUID> copies;
        int restored;
        int copied;
        int noRoom;
    }

    private PfRestore() {
    }

    static void initialize() {
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, event -> {
            folder = find(event.getServer().getServerDirectory());
            if (folder != null) {
                Path root = folder;
                backup = CompletableFuture.supplyAsync(() -> read(root));
            }
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> {
            folder = null;
            backup = null;
        });
    }

    private static Path find(Path server) {
        try (Stream<Path> files = Files.list(server)) {
            return files.filter(path -> path.getFileName().toString().startsWith(FOLDER) && Files.isDirectory(path))
                    .sorted().findFirst().orElse(null);
        } catch (IOException e) {
            Chimera.LOGGER.warn("Chimera: couldn't look for an {} folder: {}", FOLDER, e.toString());
            return null;
        }
    }

    // ---- Reading the backup (not on the server thread) ----

    private static Backup read(Path root) {
        long start = System.nanoTime();
        Backup result = new Backup(new HashMap<>(), new HashMap<>());
        List<Path> files;
        try (Stream<Path> all = Files.walk(root)) {
            files = all.filter(path -> path.toString().endsWith(".dat") && !path.startsWith(root.resolve("replaced")))
                    .sorted().toList();
        } catch (IOException | RuntimeException e) {
            Chimera.LOGGER.error("Chimera: couldn't read {}", root, e);
            return result;
        }
        for (Path file : files) {
            try {
                collect(readTag(file), result, owner(file), 0);
            } catch (IOException | RuntimeException e) {
                Chimera.LOGGER.warn("Chimera: couldn't read {}: {}", file, e.toString());
            }
        }
        Chimera.LOGGER.info("Chimera: {} Project Fusion fusion(s) found in {} file(s) of {} ({} ms, in the background)",
                result.fusions.size(), files.size(), root.getFileName(), (System.nanoTime() - start) / 1_000_000);
        return result;
    }

    /** Cobblemon names party and PC files after their player. */
    private static UUID owner(Path file) {
        try {
            return UUID.fromString(file.getFileName().toString().replace(".dat", ""));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static CompoundTag readTag(Path file) throws IOException {
        try (InputStream raw = Files.newInputStream(file);
             PushbackInputStream in = new PushbackInputStream(new java.io.BufferedInputStream(raw), 2)) {
            int first = in.read();
            int second = in.read();
            if (second >= 0) {
                in.unread(second);
            }
            if (first >= 0) {
                in.unread(first);
            }
            return first == 0x1F && second == 0x8B ? NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap())
                    : NbtIo.read(new DataInputStream(in), NbtAccounter.unlimitedHeap());
        }
    }

    /** Every saved Pokémon with Project Fusion's data, wherever it is in the file (party slot, PC box...). */
    private static void collect(CompoundTag tag, Backup result, UUID owner, int depth) {
        if (tag.contains("PersistentData", Tag.TAG_COMPOUND) && tag.hasUUID("UUID")) {
            CompoundTag saved = PfMigration.pfSaved(tag.getCompound("PersistentData"));
            if (saved != null) {
                UUID id = tag.getUUID("UUID");
                result.fusions.put(id, tag);
                if (owner != null) {
                    result.owners.computeIfAbsent(owner, key -> new HashSet<>()).add(id);
                }
            }
            return;
        }
        if (depth >= 6) {
            return;
        }
        for (String key : tag.getAllKeys()) {
            Tag child = tag.get(key);
            if (child instanceof CompoundTag compound) {
                collect(compound, result, owner, depth + 1);
            } else if (child instanceof ListTag list) {
                for (Tag entry : list) {
                    if (entry instanceof CompoundTag compound) {
                        collect(compound, result, owner, depth + 1);
                    }
                }
            }
        }
    }

    // ---- Giving it back ----

    static void onLogin(ServerPlayer player) {
        CompletableFuture<Backup> reading = backup;
        if (reading == null) {
            return;
        }
        MinecraftServer server = player.server;
        reading.thenAcceptAsync(found -> {
            if (!player.hasDisconnected() && !found.fusions.isEmpty()) {
                restore(player, found);
            }
        }, server);
    }

    /** A few per step in the server's spare time, so a player with a hundred fusions never makes the server wait. */
    private static final int PER_STEP = 3;

    private static void restore(ServerPlayer player, Backup found) {
        Ledger ledger = Ledger.of(player.server);
        Run run = new Run();
        for (Pokemon pokemon : all(player)) {
            if (found.fusions.containsKey(pokemon.getUuid()) && FusionData.isFusion(pokemon)
                    && !ledger.has(pokemon.getUuid())) {
                run.repairs.add(pokemon.getUuid());
            }
        }
        step(player, found, run);
    }

    private static List<Pokemon> all(ServerPlayer player) {
        List<Pokemon> all = new ArrayList<>();
        try {
            Cobblemon.INSTANCE.getStorage().getParty(player).forEach(all::add);
            for (PCStore pc : Cobblemon.INSTANCE.getStorage().getPCs(player.getUUID(), player.registryAccess())) {
                pc.forEach(all::add);
            }
        } catch (RuntimeException e) {
            Chimera.LOGGER.error("Chimera: couldn't look through the fusions of {}", player.getName().getString(), e);
        }
        return all;
    }

    private static void step(ServerPlayer player, Backup found, Run run) {
        if (player.hasDisconnected()) {
            return; // the rest the next time
        }
        for (int i = 0; i < PER_STEP && !run.repairs.isEmpty(); i++) {
            UUID id = run.repairs.poll();
            try {
                if (one(player, id, found, run)) {
                    run.restored++;
                }
            } catch (RuntimeException e) {
                failed(player, id, e);
            }
        }
        if (run.repairs.isEmpty()) {
            if (run.copies == null) {
                run.copies = replaced(player, found, run);
            } else {
                UUID id = run.copies.poll(); // one per step: a copy takes longer than a repair
                try {
                    if (id != null) {
                        copy(player, id, found, run);
                    }
                } catch (RuntimeException e) {
                    failed(player, id, e);
                }
            }
        }
        if (!run.repairs.isEmpty() || !run.copies.isEmpty()) {
            player.server.tell(new TickTask(player.server.getTickCount() + 1, () -> step(player, found, run)));
        } else {
            finish(player, run);
        }
    }

    private static void failed(ServerPlayer player, UUID id, RuntimeException e) {
        Chimera.LOGGER.error("Chimera: restoring the old fusion {} of {} failed", id, player.getName().getString(), e);
    }

    private static void finish(ServerPlayer player, Run run) {
        if (run.restored + run.copied + run.noRoom > 0) {
            Chimera.LOGGER.info("Chimera: {} old fusion(s) of {} got back what they lost, {} replaced one(s) came back as"
                    + " a copy, {} had no room", run.restored, player.getName().getString(), run.copied, run.noRoom);
        }
        if (run.restored > 0) {
            player.sendSystemMessage(Component.translatable("message.nimm_chimera.pf_restored", run.restored));
        }
        if (run.copied > 0) {
            player.sendSystemMessage(Component.translatable("message.nimm_chimera.pf_copied", run.copied));
        }
        if (run.noRoom > 0) {
            player.sendSystemMessage(Component.translatable("message.nimm_chimera.pf_no_room", run.noRoom));
        }
    }

    // ---- Copies of fusions that were replaced since ----

    /** This player's old fusions that no longer exist, but at least one of their two Pokémon does. */
    private static ArrayDeque<UUID> replaced(ServerPlayer player, Backup found, Run run) {
        ArrayDeque<UUID> copies = new ArrayDeque<>();
        Ledger ledger = Ledger.of(player.server);
        List<UUID> open = found.owners.getOrDefault(player.getUUID(), Set.of()).stream()
                .filter(id -> !ledger.has(id)).sorted().toList();
        if (open.isEmpty()) {
            return copies;
        }
        Set<UUID> untouched = new HashSet<>();
        Set<UUID> parts = new HashSet<>();
        for (Pokemon pokemon : all(player)) {
            UUID id = pokemon.getUuid();
            if (!FusionData.isFusion(pokemon)) {
                parts.add(id);
            } else if (found.fusions.containsKey(id) && !run.changed.contains(id)) {
                untouched.add(id); // out of its ball: repaired the next time
            } else {
                parts.add(id);
                for (UUID part : FusionData.partIds(pokemon)) {
                    parts.add(part);
                }
            }
        }
        List<UUID> gone = new ArrayList<>();
        for (UUID id : open) {
            if (untouched.contains(id)) {
                continue;
            }
            CompoundTag head = saved(found, id).getCompound("head");
            CompoundTag body = saved(found, id).getCompound("body");
            // Project Fusion gave the fusion the id of its body
            if (parts.contains(id) || head.hasUUID("UUID") && parts.contains(head.getUUID("UUID"))
                    || body.hasUUID("UUID") && parts.contains(body.getUUID("UUID"))) {
                copies.add(id);
            } else {
                gone.add(id);
            }
        }
        if (!gone.isEmpty()) {
            Chimera.LOGGER.info("Chimera: nothing is left with {} of {} old fusion(s) (released, traded or stored"
                    + " elsewhere), no copies: {}", player.getName().getString(), gone.size(), gone);
        }
        return copies;
    }

    private static CompoundTag saved(Backup found, UUID fusion) {
        return PfMigration.pfSaved(found.fusions.get(fusion).getCompound("PersistentData"));
    }

    private static void copy(ServerPlayer player, UUID id, Backup found, Run run) {
        if (Ledger.of(player.server).has(id)) {
            return;
        }
        RegistryAccess registries = player.registryAccess();
        Pokemon fused = FusionData.load(registries, found.fusions.get(id));
        fused.swapHeldItem(ItemStack.EMPTY, false, false);
        Pokemon copy = PfMigration.convert(fused, registries);
        if (copy == null) {
            return;
        }
        copy.setUuid(UUID.randomUUID());
        ownPart(copy, FusionPart.HEAD, FusionData.readHead(copy, registries), registries);
        ownPart(copy, FusionPart.BODY, FusionData.readBody(copy, registries), registries);
        copy.heal();
        if (!Cobblemon.INSTANCE.getStorage().getPC(player).add(copy)) {
            run.noRoom++; // the next time
            return;
        }
        Ledger.of(player.server).add(id);
        run.copied++;
        Chimera.LOGGER.info("Chimera: {} gets a copy of the old fusion {} ({})", player.getName().getString(), id,
                copy.getDisplayName(false).getString());
        itemBack(player, FusionData.load(registries, saved(found, id).getCompound("head")));
    }

    private static boolean one(ServerPlayer player, UUID id, Backup found, Run run) {
        Ledger ledger = Ledger.of(player.server);
        RegistryAccess registries = player.registryAccess();
        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
        for (int slot = 0; slot < party.size(); slot++) {
            Pokemon pokemon = party.get(slot);
            if (pokemon != null && pokemon.getUuid().equals(id)) {
                // One that is out of its ball (or in a battle) waits for the next time the player joins
                Pokemon better = pokemon.getEntity() == null ? better(player, pokemon, found, run, registries)
                        : null;
                if (better != null) {
                    party.set(slot, better);
                    ledger.add(id);
                }
                return better != null;
            }
        }
        for (PCStore pc : Cobblemon.INSTANCE.getStorage().getPCs(player.getUUID(), registries)) {
            Pokemon pokemon = pc.get(id);
            if (pokemon != null && pokemon.getStoreCoordinates().get() != null
                    && pokemon.getStoreCoordinates().get().getPosition() instanceof PCPosition position) {
                Pokemon better = better(player, pokemon, found, run, registries);
                if (better != null) {
                    pc.set(position, better);
                    ledger.add(id);
                }
                return better != null;
            }
        }
        return false;
    }

    /** The fusion as the backup knows it plus what happened since, or null if there is nothing to do. */
    private static Pokemon better(ServerPlayer player, Pokemon current, Backup found, Run run,
                                  RegistryAccess registries) {
        CompoundTag old = found.fusions.get(current.getUuid());
        try {
            Pokemon fused = FusionData.load(registries, old);
            Pokemon better = PfMigration.convert(fused, registries);
            if (better == null || !java.util.Arrays.equals(FusionData.partSpeciesIds(better),
                    FusionData.partSpeciesIds(current))) {
                // One of the two evolved since, or the body was fused anew: its owner gets a copy of the old one
                Chimera.LOGGER.info("Chimera: fusion {} of {} changed since the backup and stays as it is",
                        current.getUuid(), player.getName().getString());
                run.changed.add(current.getUuid());
                return null;
            }
            keepReplaced(current, registries);
            better.addExperience(SOURCE, FusionData.experienceGained(current));
            BaseFusion.addTrainingSince(better, current, FusionData.readHead(current, registries),
                    FusionData.readBody(current, registries));
            BaseFusion.useMovesOf(better, current);
            better.setFriendship(Math.max(better.getFriendship(), current.getFriendship()), false);
            better.setNickname(current.getNickname());
            better.swapHeldItem(current.heldItem().copy(), false, false);
            better.updateAspects();
            better.setCurrentHealth(Math.clamp(Math.round((double) current.getCurrentHealth()
                    / Math.max(1, current.getMaxHealth()) * better.getMaxHealth()), 0, better.getMaxHealth()));
            return better;
        } catch (RuntimeException e) {
            Chimera.LOGGER.error("Chimera: couldn't restore fusion {} of {}, it stays as it is", current.getUuid(),
                    player.getName().getString(), e);
            return null;
        }
    }

    /** A part of a copy: another Pokémon than the one the player still has, without its item. */
    private static void ownPart(Pokemon copy, FusionPart which, Pokemon part, RegistryAccess registries) {
        part.setUuid(UUID.randomUUID());
        part.swapHeldItem(ItemStack.EMPTY, false, false);
        FusionData.writePart(copy, which, part, registries);
    }

    /** The lossy conversion dropped what the head held before it was fused: it goes to the owner, not onto the copy. */
    private static void itemBack(ServerPlayer player, Pokemon head) {
        ItemStack item = head.heldItem().copy();
        if (item.isEmpty()) {
            return;
        }
        Component name = item.getHoverName();
        Chimera.LOGGER.info("Chimera: {} gets back {}, held by {} before it was fused", player.getName().getString(),
                item, head.getSpecies().getName());
        player.getInventory().placeItemBackInInventory(item);
        player.sendSystemMessage(Component.translatable("message.nimm_chimera.pf_item_back",
                head.getDisplayName(false), name));
    }

    private static void keepReplaced(Pokemon current, RegistryAccess registries) {
        try {
            Path target = folder.resolve("replaced");
            Files.createDirectories(target);
            NbtIo.writeCompressed(current.saveToNBT(registries, new CompoundTag()),
                    target.resolve(current.getUuid() + ".dat"));
        } catch (IOException e) {
            throw new IllegalStateException("couldn't keep a copy of the fusion before replacing it", e);
        }
    }

    /** This fusion was converted with everything it had (or restored): never again. */
    static void done(MinecraftServer server, UUID fusion) {
        Ledger.of(server).add(fusion);
    }

    /** The fusions already dealt with, saved with the world. */
    private static final class Ledger extends SavedData {
        private static final String NAME = "nimm_chimera_pf_restored";
        private final Set<UUID> done = new HashSet<>();

        static Ledger of(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(
                    new Factory<>(Ledger::new, Ledger::load), NAME);
        }

        private static Ledger load(CompoundTag tag, HolderLookup.Provider registries) {
            Ledger ledger = new Ledger();
            for (Tag id : tag.getList("done", Tag.TAG_INT_ARRAY)) {
                ledger.done.add(NbtUtils.loadUUID(id));
            }
            return ledger;
        }

        boolean has(UUID id) {
            return done.contains(id);
        }

        void add(UUID id) {
            if (done.add(id)) {
                setDirty();
            }
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            ListTag list = new ListTag();
            done.forEach(id -> list.add(NbtUtils.createUUID(id)));
            tag.put("done", list);
            return tag;
        }
    }
}
