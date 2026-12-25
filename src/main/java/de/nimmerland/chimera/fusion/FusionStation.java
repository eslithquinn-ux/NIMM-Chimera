/*
 * NIMM Chimera - Fusion Station (server side). Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.fusion;

import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.RenderablePokemon;
import de.nimmerland.chimera.FusionConfig;
import de.nimmerland.chimera.genetics.ChimeraGenome;
import de.nimmerland.chimera.genetics.ChimeraGenomeStorage;
import de.nimmerland.chimera.genetics.ChimeraOptions;
import de.nimmerland.chimera.genetics.FusionMode;
import de.nimmerland.chimera.item.FusionInjectorItem;
import de.nimmerland.chimera.item.ModItems;
import de.nimmerland.chimera.network.FusionPartView;
import de.nimmerland.chimera.network.FusionPreview;
import de.nimmerland.chimera.network.FusionResultPayload;
import de.nimmerland.chimera.network.ModNetworking;
import de.nimmerland.chimera.network.OpenStationPayload;
import de.nimmerland.chimera.network.StationActionPayload;
import de.nimmerland.chimera.network.StationEntry;
import de.nimmerland.chimera.network.StationMon;
import de.nimmerland.chimera.network.StationPreviewPayload;
import de.nimmerland.chimera.network.StationPreviewRequestPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Fusion Station: one screen for everything the Fusion Injector does (fuse, separate, re-fuse in another order,
 * mode or typing). The client only shows and asks; every button is checked again here before anything happens.
 *
 * Performance: nothing ticks. Work happens only when the player opens the screen, picks a pair (one preview) or
 * presses a button; previews are rate-limited per player.
 */
public final class FusionStation {

    /** Players with the station open: requests from anyone else are ignored. */
    private static final Set<UUID> OPEN = new HashSet<>();
    /** Preview rate limit: game time of the window start and requests in it, per player. */
    private static final Map<UUID, long[]> PREVIEW_WINDOW = new HashMap<>();
    private static final int PREVIEWS_PER_SECOND = 8;

    private FusionStation() {
    }

    public static void open(ServerPlayer player) {
        if (BattleRegistry.getBattleByParticipatingPlayer(player) != null) {
            player.sendSystemMessage(Component.translatable("message.fusionmon.in_battle"));
            return;
        }
        if (FusionWorldAnimation.isPlaying(player)) {
            player.sendSystemMessage(Component.translatable("message.fusionmon.fusion_in_progress"));
            return;
        }
        if (FusionSelection.partyOf(player).isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.fusionmon.not_enough_pokemon"));
            return;
        }
        FusionSelection.forget(player);
        OPEN.add(player.getUUID());
        ModNetworking.send(player, payload(player, false));
    }

    public static void forget(ServerPlayer player) {
        OPEN.remove(player.getUUID());
        PREVIEW_WINDOW.remove(player.getUUID());
    }

    private static void refresh(ServerPlayer player) {
        if (OPEN.contains(player.getUUID())) {
            ModNetworking.send(player, payload(player, true));
        }
    }

    private static OpenStationPayload payload(ServerPlayer player, boolean refresh) {
        List<StationEntry> entries = new ArrayList<>();
        for (Pokemon pokemon : FusionSelection.partyOf(player)) {
            StationMon mon = mon(pokemon);
            if (!FusionData.isFusion(pokemon)) {
                entries.add(new StationEntry(pokemon.getUuid(), mon, false, 0, "", null, null));
                continue;
            }
            // Its parts as they come out (with the experience gained as a fusion), quietly: a fusion whose parts
            // can't be read is listed as a plain Pokémon (nothing to separate)
            FusionService.Parts parts = FusionService.readPartsQuietly(player, pokemon);
            if (parts == null) {
                entries.add(new StationEntry(pokemon.getUuid(), mon, false, 0, "", null, null));
                continue;
            }
            FusionService.giveFusionExperience(pokemon, parts);
            ChimeraGenome genome = ChimeraGenomeStorage.read(pokemon);
            entries.add(new StationEntry(pokemon.getUuid(), mon, true, ChimeraOptions.mode(pokemon).ordinal(),
                    genome != null ? genome.rarity().id() : "", mon(parts.head()), mon(parts.body())));
        }
        return new OpenStationPayload(entries, FusionService.hasRoomForBody(player), countInjectors(player),
                refresh);
    }

    private static StationMon mon(Pokemon pokemon) {
        List<String> types = new ArrayList<>(2);
        for (ElementalType type : pokemon.getTypes()) {
            types.add(type.getName());
        }
        return new StationMon(FusionPartView.of(pokemon), types,
                Component.translatable(pokemon.getNature().getDisplayName()),
                FusionSelection.natureEffect(pokemon.getNature()),
                Component.translatable(pokemon.getAbility().getDisplayName()),
                Component.translatable(pokemon.getAbility().getDescription()));
    }

    private static int countInjectors(ServerPlayer player) {
        if (player.getAbilities().instabuild) {
            return 99;
        }
        int count = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(ModItems.FUSION_INJECTOR.get())) {
                count += stack.getCount();
            }
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (stack.is(ModItems.FUSION_INJECTOR.get())) {
                count += stack.getCount();
            }
        }
        return count;
    }

    // ---- Preview ----

    public static void handlePreview(ServerPlayer player, StationPreviewRequestPayload request) {
        if (!OPEN.contains(player.getUUID()) || !allowPreview(player)) {
            return;
        }
        Pair pair = resolve(player, request.headId(), request.bodyId(), request.refuse(), request.swapped(), true);
        if (pair == null) {
            return;
        }
        FusionPreview base = FusionSelection.preview(player, pair.head, pair.body);
        // Head/Body look: the body in the head's colours (see FusionAspects.COLOUR_MODE)
        java.util.Set<String> colourAspects = new HashSet<>(base.model().getAspects());
        colourAspects.add(FusionAspects.COLOUR_MODE);
        FusionPreview preview = new FusionPreview(base.name(), base.types(), base.level(), base.baseStats(),
                new RenderablePokemon(base.model().getSpecies(), colourAspects, ItemStack.EMPTY), base.discovered());
        ChimeraGenome genome = genomeFor(player, pair.head, pair.body);
        java.util.Set<String> aspects = new HashSet<>(base.model().getAspects());
        genome.addAspects(aspects);
        FusionPreview chimera = new FusionPreview(preview.name(), preview.types(), preview.level(),
                preview.baseStats(),
                new RenderablePokemon(preview.model().getSpecies(), aspects, ItemStack.EMPTY), preview.discovered());
        List<String> allowed = new ArrayList<>();
        for (ElementalType type : ChimeraOptions.allowedTypes(pair.head, pair.body)) {
            allowed.add(type.getName());
        }
        ModNetworking.send(player, new StationPreviewPayload(request.requestId(), preview, chimera, allowed,
                genome.rarity().id()));
    }

    private static boolean allowPreview(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        long[] window = PREVIEW_WINDOW.computeIfAbsent(player.getUUID(), id -> new long[]{now, 0});
        if (now - window[0] >= 20) {
            window[0] = now;
            window[1] = 0;
        }
        return ++window[1] <= PREVIEWS_PER_SECOND;
    }

    private static ChimeraGenome genomeFor(ServerPlayer player, Pokemon head, Pokemon body) {
        return ChimeraGenome.forPair(player.serverLevel().getSeed(), head.getUuid(), body.getUuid());
    }

    private record Pair(Pokemon head, Pokemon body, Pokemon fused, FusionService.Parts parts) {
    }

    /**
     * The head and body for a request: two different, unfused party Pokémon, or the parts of a party fusion
     * (swapped = its body becomes the head). Null if the party changed.
     */
    private static Pair resolve(ServerPlayer player, UUID headId, UUID bodyId, boolean refuse, boolean swapped,
                                boolean forPreview) {
        if (refuse) {
            Pokemon fused = FusionSelection.findFusion(player, headId);
            if (fused == null) {
                return null;
            }
            FusionService.Parts parts = forPreview ? FusionService.readPartsQuietly(player, fused)
                    : FusionService.readParts(player, fused);
            if (parts == null) {
                return null;
            }
            if (forPreview) {
                // As they will come out: with the experience gained and the mega / item form they carry
                FusionService.giveFusionExperience(fused, parts);
                FusionMegas.previewMega(fused, parts);
                FusionItemForms.preview(fused, parts);
                FusionUltra.preview(fused, parts);
            }
            return swapped ? new Pair(parts.body(), parts.head(), fused, parts)
                    : new Pair(parts.head(), parts.body(), fused, parts);
        }
        if (headId.equals(bodyId)) {
            return null;
        }
        Pokemon head = FusionSelection.findValid(player, headId);
        Pokemon body = FusionSelection.findValid(player, bodyId);
        return head != null && body != null ? new Pair(head, body, null, null) : null;
    }

    // ---- Buttons ----

    public static void handleAction(ServerPlayer player, StationActionPayload action) {
        if (action.action() == StationActionPayload.Action.CLOSE) {
            forget(player);
            return;
        }
        if (!OPEN.contains(player.getUUID())) {
            return;
        }
        if (BattleRegistry.getBattleByParticipatingPlayer(player) != null) {
            player.sendSystemMessage(Component.translatable("message.fusionmon.in_battle"));
            return;
        }
        if (FusionWorldAnimation.isPlaying(player)) {
            player.sendSystemMessage(Component.translatable("message.fusionmon.fusion_in_progress"));
            return;
        }
        switch (action.action()) {
            case FUSE -> fuse(player, action);
            case REFUSE -> refuse(player, action);
            case SEPARATE -> separate(player, action);
            default -> {
            }
        }
    }

    private static FusionService.Options options(ServerPlayer player, StationActionPayload action, Pokemon head,
                                                 Pokemon body) {
        FusionMode mode = FusionMode.byOrdinal(action.mode());
        // Only types of the two parts; anything else (a cheating client) falls back to the calculated typing
        List<String> types = ChimeraOptions.validTypes(head, body, action.primaryType(), action.secondaryType());
        return new FusionService.Options(mode, types,
                mode == FusionMode.CHIMERA ? genomeFor(player, head, body) : null);
    }

    private static void fuse(ServerPlayer player, StationActionPayload action) {
        Pair pair = resolve(player, action.headId(), action.bodyId(), false, false, false);
        if (pair == null) {
            player.sendSystemMessage(Component.translatable("message.fusionmon.selection_changed"));
            refresh(player);
            return;
        }
        Pokemon head = pair.head;
        Pokemon body = pair.body;
        if (FusionSelection.changingForm(player, head, body)) {
            return;
        }
        FusionService.Options options = options(player, action, head, body);
        if (!FusionInjectorItem.consumeOne(player)) {
            player.sendSystemMessage(Component.translatable("message.fusionmon.no_injector"));
            return;
        }
        // The screen closes for the animation: the station is done until the injector is used again
        forget(player);
        boolean natureFromBody = action.natureFromBody();
        boolean abilityFromBody = action.abilityFromBody();
        if (FusionWorldAnimation.canPlay(player, head, body)) {
            UUID headId = head.getUuid();
            UUID bodyId = body.getUuid();
            FusionWorldAnimation.start(player, head, body, () -> FusionSelection.fuseAfterAnimation(player, headId,
                    bodyId, natureFromBody, abilityFromBody, options));
            ModNetworking.send(player, new FusionResultPayload(true));
            return;
        }
        FusionSelection.fuseNow(player, head, body, natureFromBody, abilityFromBody, options);
        ModNetworking.send(player, new FusionResultPayload(false));
    }

    private static void refuse(ServerPlayer player, StationActionPayload action) {
        Pair pair = resolve(player, action.headId(), action.bodyId(), true, action.swapped(), false);
        if (pair == null) {
            player.sendSystemMessage(Component.translatable("message.fusionmon.selection_changed"));
            refresh(player);
            return;
        }
        if (FusionSelection.changingForm(player, pair.fused)) {
            return;
        }
        FusionService.Options options = options(player, action, pair.head, pair.body);
        if (!FusionInjectorItem.useOne(player, FusionConfig.reverseConsumesInjector())) {
            player.sendSystemMessage(Component.translatable("message.fusionmon.no_injector"));
            return;
        }
        forget(player);
        Component headName = pair.head.getDisplayName(false);
        Component bodyName = pair.body.getDisplayName(false);
        // FusionService.reverse: swapped = keep the old head as head (its default turns the order around)
        FusionService.reverse(player, pair.fused, pair.parts, !action.swapped(), action.natureFromBody(),
                action.abilityFromBody(), options);
        player.sendSystemMessage(Component.translatable("message.fusionmon.reversed", headName, bodyName));
        ModNetworking.send(player, new FusionResultPayload(false));
    }

    private static void separate(ServerPlayer player, StationActionPayload action) {
        Pokemon fused = FusionSelection.findFusion(player, action.headId());
        if (fused == null) {
            player.sendSystemMessage(Component.translatable("message.fusionmon.selection_changed"));
            refresh(player);
            return;
        }
        if (FusionSelection.changingForm(player, fused)) {
            return;
        }
        FusionService.Parts parts = FusionService.prepareUnfuse(player, fused);
        if (parts == null) {
            refresh(player);
            return;
        }
        if (!FusionInjectorItem.useOne(player, FusionConfig.unfuseConsumesInjector())) {
            player.sendSystemMessage(Component.translatable("message.fusionmon.no_injector"));
            return;
        }
        Component fusedName = fused.getDisplayName(false);
        FusionService.unfuse(player, fused, parts);
        player.sendSystemMessage(Component.translatable("message.fusionmon.unfused", fusedName));
        // The station stays open with the new party
        refresh(player);
    }
}
