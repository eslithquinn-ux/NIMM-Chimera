/*
 * NIMM Chimera - Project Fusion switch-over. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.compat.pf;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.abilities.Abilities;
import com.cobblemon.mod.common.api.abilities.AbilityTemplate;
import com.cobblemon.mod.common.api.pokeball.PokeBalls;
import com.cobblemon.mod.common.api.storage.party.PlayerPartyStore;
import com.cobblemon.mod.common.api.storage.pc.PCStore;
import com.cobblemon.mod.common.pokeball.PokeBall;
import com.cobblemon.mod.common.pokemon.Pokemon;
import de.nimmerland.chimera.Chimera;
import de.nimmerland.chimera.fusion.FusionData;
import de.nimmerland.chimera.fusion.BaseFusion;
import de.nimmerland.chimera.fusion.FusionService;
import de.nimmerland.chimera.genetics.ChimeraGenomeStorage;
import de.nimmerland.chimera.genetics.ChimeraOptions;
import de.nimmerland.chimera.genetics.FusionMode;
import de.nimmerland.chimera.item.ChimeraBall;
import de.nimmerland.chimera.platform.Platform;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Chimera replaces Project Fusion (Es, 2026-12-25). When PF is NOT installed:
 *
 *  - every PF block, item and fluid id is an alias of its replacement (PfReplacements), so chunks, chests and
 *    inventories load with the replacement in place, as they are read: nothing scans the world;
 *  - old fusers and mutation chambers load as Chimera stand-ins that give their contents back once (PfFuserBlock,
 *    PfChamberBlock);
 *  - Pokemon caught in a Fusion Ball show the Chimera Ball;
 *  - PF fusions in a player's party and PCs become Chimera Head/Body fusions when they log in.
 *
 * With PF still installed nothing here does anything (its own ids win), so both can sit in one test pack.
 */
public final class PfMigration {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Chimera.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Chimera.MOD_ID);

    public static final DeferredBlock<PfFuserBlock> FUSER = BLOCKS.register("pf_fuser",
            () -> new PfFuserBlock(BlockBehaviour.Properties.of().strength(5.0F, 1200.0F).noOcclusion()
                    .noLootTable().sound(SoundType.METAL)));
    public static final DeferredBlock<PfChamberBlock> CHAMBER = BLOCKS.register("pf_mutation_chamber",
            () -> new PfChamberBlock(BlockBehaviour.Properties.of().strength(5.0F, 1200.0F).noOcclusion()
                    .noLootTable().sound(SoundType.METAL)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PfFuserBlockEntity>> FUSER_ENTITY =
            BLOCK_ENTITIES.register("pf_fuser",
                    () -> BlockEntityType.Builder.of(PfFuserBlockEntity::new, FUSER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PfChamberBlockEntity>> CHAMBER_ENTITY =
            BLOCK_ENTITIES.register("pf_mutation_chamber",
                    () -> BlockEntityType.Builder.of(PfChamberBlockEntity::new, CHAMBER.get()).build(null));

    private PfMigration() {
    }

    public static boolean active() {
        return !Platform.isModLoaded(PfReplacements.PF);
    }

    public static void initialize(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        if (!active()) {
            return;
        }
        PfReplacements.load();
        PfRestore.initialize();
        modBus.addListener(RegisterEvent.class, PfMigration::aliases);
        modBus.addListener(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent.class,
                event -> event.enqueueWork(PfMigration::ballAlias));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                convertStores(player);
                PfRestore.onLogin(player);
            }
        });
    }

    private static ResourceLocation pf(String path) {
        return ResourceLocation.fromNamespaceAndPath(PfReplacements.PF, path);
    }

    private static ResourceLocation target(String id) {
        return ResourceLocation.parse(id.contains(":") ? id : PfReplacements.PF + ":" + id);
    }

    private static void aliases(RegisterEvent event) {
        if (event.getRegistryKey().equals(Registries.BLOCK)) {
            PfReplacements.BLOCKS.forEach((from, to) -> alias(BuiltInRegistries.BLOCK, from, to));
        } else if (event.getRegistryKey().equals(Registries.ITEM)) {
            for (String block : PfReplacements.BLOCKS.keySet()) {
                String item = PfReplacements.itemFor(block);
                if (item != null) {
                    alias(BuiltInRegistries.ITEM, block, item);
                }
            }
            PfReplacements.ITEMS.forEach((from, to) -> alias(BuiltInRegistries.ITEM, from, to));
        } else if (event.getRegistryKey().equals(Registries.FLUID)) {
            PfReplacements.FLUIDS.forEach((from, to) -> alias(BuiltInRegistries.FLUID, from, to));
        } else if (event.getRegistryKey().equals(Registries.BLOCK_ENTITY_TYPE)) {
            alias(BuiltInRegistries.BLOCK_ENTITY_TYPE, "fuser", "nimm_chimera:pf_fuser");
            alias(BuiltInRegistries.BLOCK_ENTITY_TYPE, "mutation_chamber", "nimm_chimera:pf_mutation_chamber");
        } else if (event.getRegistryKey().equals(Registries.VILLAGER_PROFESSION)) {
            alias(BuiltInRegistries.VILLAGER_PROFESSION, "geneticist", "minecraft:none");
        }
    }

    private static void alias(Registry<?> registry, String from, String to) {
        try {
            registry.addAlias(pf(from), target(to));
        } catch (RuntimeException e) {
            Chimera.LOGGER.warn("Chimera: couldn't map Project Fusion {} -> {}", from, to, e);
        }
    }

    /** Pokemon caught in PF's Fusion Ball load with the Chimera Ball (Cobblemon looks balls up by id). */
    @SuppressWarnings("unchecked")
    private static void ballAlias() {
        PokeBall ball = ChimeraBall.ball();
        if (ball == null) {
            return;
        }
        try {
            Field defaults = PokeBalls.class.getDeclaredField("defaults");
            defaults.setAccessible(true);
            ((Map<ResourceLocation, PokeBall>) defaults.get(null)).putIfAbsent(pf("fusion_ball"), ball);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Chimera.LOGGER.warn("Chimera: couldn't map the Fusion Ball to the Chimera Ball", e);
        }
    }

    // ---- Pokemon ----

    /** PF keeps the original head and body in persistentData under this key (older versions: a legacy key). */
    private static CompoundTag pfSaved(Pokemon pokemon) {
        return pfSaved(pokemon.getPersistentData());
    }

    static CompoundTag pfSaved(CompoundTag data) {
        for (String key : data.getAllKeys()) {
            if (key.equals(PfReplacements.PF) || key.startsWith("cobblemon_fusion") || key.equals("projectfusion")) {
                CompoundTag saved = data.getCompound(key);
                if (saved.contains("head") && saved.contains("body")) {
                    return saved;
                }
            }
        }
        return null;
    }

    private static void clearPf(Pokemon pokemon) {
        CompoundTag data = pokemon.getPersistentData().copy();
        data.remove(PfReplacements.PF);
        data.remove("projectfusion");
        pokemon.getPersistentData().getAllKeys().stream().filter(key -> key.startsWith("cobblemon_fusion"))
                .toList().forEach(data::remove);
        pokemon.setPersistentData$common(data);
        // PF's marker aspect ("projectfusion_...") goes too
        java.util.Set<String> forced = new java.util.HashSet<>(pokemon.getForcedAspects());
        if (forced.removeIf(aspect -> aspect.startsWith("projectfusion_"))) {
            pokemon.setForcedAspects(forced);
        }
    }

    /**
     * A PF fusion as a Chimera Base Fusion, or null if it isn't one. In PF the visible Pokémon was the body living on, so
     * everything it is now stays: level and experience, IVs, EVs, ability, nature, shiny, alpha, nickname, friendship,
     * moves, items, ball and its id. Both parts are kept exactly as PF saved them, with the item the head held.
     */
    public static Pokemon convert(Pokemon fused, RegistryAccess registries) {
        CompoundTag saved = pfSaved(fused);
        if (saved == null || FusionData.isFusion(fused)) {
            return null;
        }
        Pokemon head;
        Pokemon body;
        try {
            head = FusionData.load(registries, saved.getCompound("head"));
            body = FusionData.load(registries, saved.getCompound("body"));
        } catch (RuntimeException e) {
            Chimera.LOGGER.error("Chimera: couldn't read the parts of Project Fusion fusion {}", fused.getUuid(), e);
            return null;
        }
        // The body's item is the one the fusion holds now; the head's stays with the saved head
        body.swapHeldItem(ItemStack.EMPTY, false, false);
        int earned = Math.max(0, fused.getExperience() - body.getExperience());
        boolean fainted = fused.getCurrentHealth() <= 0;
        FusionService.makeFusion(registries, head, body, true, true, FusionMode.BASE);
        head.swapHeldItem(ItemStack.EMPTY, false, false);
        ChimeraGenomeStorage.clear(head);
        ChimeraOptions.write(head, FusionMode.BASE, List.of());
        BaseFusion.markRules(head);

        BaseFusion.continueAs(head, fused);
        BaseFusion.addMoves(head, fused);
        FusionData.setStartExperience(head, head.getExperience() - earned);
        head.setNature(fused.getNature());
        head.setMintedNature(fused.getMintedNature());
        // While mega evolved, PF keeps the fusion's own ability aside
        AbilityTemplate own = Abilities.get(saved.getString("megaOwnAbility"));
        head.updateAbility((own != null ? own : fused.getAbility().getTemplate()).create(true, Priority.NORMAL));
        if (fused.getShiny()) {
            head.setShiny(true);
        }
        if (fused.isAlpha()) {
            head.setAlpha(true);
        }
        head.setUuid(fused.getUuid());
        if (fused.getNickname() != null) {
            head.setNickname(fused.getNickname().copy());
        }
        ItemStack item = fused.heldItem();
        if (!item.isEmpty()) {
            head.swapHeldItem(item.copy(), false, false);
        }
        clearPf(head);
        head.updateAspects();
        // Its HP was measured without Project Fusion's stats, so there is no right share of them: rested, or fainted
        head.setCurrentHealth(fainted ? 0 : head.getMaxHealth());
        return head;
    }

    /** At login: every PF fusion in the party and the PCs becomes a Chimera one (same slot). */
    private static void convertStores(ServerPlayer player) {
        RegistryAccess registries = player.registryAccess();
        int converted = 0;
        try {
            PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
            for (int slot = 0; slot < party.size(); slot++) {
                Pokemon pokemon = party.get(slot);
                Pokemon chimera = pokemon != null ? convert(pokemon, registries) : null;
                if (chimera != null) {
                    party.set(slot, chimera);
                    PfRestore.done(player.server, chimera.getUuid());
                    converted++;
                }
            }
            for (PCStore pc : Cobblemon.INSTANCE.getStorage().getPCs(player.getUUID(), registries)) {
                List<Pokemon> all = new ArrayList<>();
                pc.forEach(all::add);
                for (Pokemon pokemon : all) {
                    Pokemon chimera = convert(pokemon, registries);
                    if (chimera != null && pokemon.getStoreCoordinates().get() != null) {
                        var position = pokemon.getStoreCoordinates().get().getPosition();
                        if (position instanceof com.cobblemon.mod.common.api.storage.pc.PCPosition pcPosition) {
                            pc.set(pcPosition, chimera);
                            PfRestore.done(player.server, chimera.getUuid());
                            converted++;
                        }
                    }
                }
            }
        } catch (RuntimeException e) {
            Chimera.LOGGER.error("Chimera: Project Fusion conversion failed for {}", player.getName().getString(), e);
        }
        if (converted > 0) {
            Chimera.LOGGER.info("Chimera: converted {} Project Fusion fusion(s) of {}", converted,
                    player.getName().getString());
            player.sendSystemMessage(Component.translatable("message.nimm_chimera.pf_converted", converted));
        }
    }

    /** A Pokemon from an old fuser into its owner's PC (offline too). False if it couldn't be stored. */
    static boolean giveToPc(ServerLevel level, UUID owner, CompoundTag tag) {
        RegistryAccess registries = level.registryAccess();
        Pokemon pokemon;
        try {
            pokemon = FusionData.load(registries, tag);
        } catch (RuntimeException e) {
            Chimera.LOGGER.error("Chimera: unreadable Pokemon in an old fuser for {}: {}", owner, tag, e);
            return false;
        }
        Pokemon chimera = convert(pokemon, registries);
        if (chimera != null) {
            PfRestore.done(level.getServer(), chimera.getUuid());
        }
        try {
            return Cobblemon.INSTANCE.getStorage().getPC(owner, registries).add(chimera != null ? chimera : pokemon);
        } catch (RuntimeException e) {
            Chimera.LOGGER.error("Chimera: couldn't open {}'s PC", owner, e);
            return false;
        }
    }
}
