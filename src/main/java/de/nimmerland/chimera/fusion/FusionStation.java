/*
 * NIMM Chimera - Fusion Station (server side). Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.fusion;

import de.nimmerland.chimera.Chimera;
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
import de.nimmerland.chimera.block.ModBlocks;
import de.nimmerland.chimera.economy.CobbleDollars;
import de.nimmerland.chimera.economy.FusionPrice;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The Fusion Station: one screen for everything the Fusion Injector does (fuse, separate, re-fuse in another order,
 * mode or typing). The client only shows and asks; every button is checked again here before anything happens.
 *
 * Performance: nothing ticks. Work happens only when the player opens the screen, picks a pair (one preview) or
 * presses a button; previews are rate-limited per player.
 */
public final class FusionStation {

    /**
     * Players with the station open, and where they opened it: a Chimera Lab (its core block, checked again on every
     * button: still there, same dimension, within reach) or something they carry (lab == null: they must still carry
     * it), normally a Fusion Injector. Requests from anyone else are ignored.
     */
    private record Source(BlockPos lab, ResourceKey<Level> dimension, Predicate<ServerPlayer> carried) {
    }

    private static final Map<UUID, Source> OPEN = new HashMap<>();
    private static final double LAB_REACH_SQ = 8 * 8;
    /** Preview rate limit: game time of the window start and requests in it, per player. */
    private static final Map<UUID, long[]> PREVIEW_WINDOW = new HashMap<>();
    private static final int PREVIEWS_PER_SECOND = 8;

    private FusionStation() {
    }

    /** From the Fusion Injector. */
    public static void open(ServerPlayer player) {
        open(player, new Source(null, null, p -> FusionInjectorItem.findInjector(p) != null));
    }

    /**
     * For other mods: from an item with a Fusion Injector built in (NIMM Core's NimmPhone calls this by name).
     * {@code carried} is asked again on every button, like the injector itself.
     */
    public static void openWith(ServerPlayer player, Predicate<ServerPlayer> carried) {
        if (carried.test(player)) {
            open(player, new Source(null, null, carried));
        }
    }

    /** From a Chimera Lab (its core block). */
    public static void openLab(ServerPlayer player, BlockPos core) {
        open(player, new Source(core.immutable(), player.level().dimension(), null));
    }

    private static void open(ServerPlayer player, Source source) {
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
        OPEN.put(player.getUUID(), source);
        ModNetworking.send(player, payload(player, false));
    }

    /** The Lab this player is using plays its fusion or defusion animation for everyone around (not the injector). */
    private static void labFx(ServerPlayer player, byte kind) {
        Source source = OPEN.get(player.getUUID());
        if (source != null && source.lab() != null && player.level() instanceof net.minecraft.server.level.ServerLevel level
                && level.dimension().equals(source.dimension())) {
            ModNetworking.sendNear(level, source.lab(), new de.nimmerland.chimera.network.LabFxPayload(source.lab(), kind));
        }
    }

    public static void forget(ServerPlayer player) {
        OPEN.remove(player.getUUID());
        PREVIEW_WINDOW.remove(player.getUUID());
    }

    private static void refresh(ServerPlayer player) {
        if (OPEN.containsKey(player.getUUID())) {
            ModNetworking.send(player, payload(player, true));
        }
    }

    private static OpenStationPayload payload(ServerPlayer player, boolean refresh) {
        List<StationEntry> entries = new ArrayList<>();
        for (Pokemon pokemon : FusionSelection.partyOf(player)) {
            StationMon mon = mon(pokemon);
            if (!FusionData.isFusion(pokemon)) {
                entries.add(new StationEntry(pokemon.getUuid(), mon, false, 0, "", null, null, 0));
                continue;
            }
            // Its parts as they come out (with the experience gained as a fusion), quietly: a fusion whose parts
            // can't be read is listed as a plain Pokémon (nothing to separate)
            FusionService.Parts parts = FusionService.readPartsQuietly(player, pokemon);
            if (parts == null) {
                entries.add(new StationEntry(pokemon.getUuid(), mon, false, 0, "", null, null, 0));
                continue;
            }
            FusionService.giveFusionExperience(pokemon, parts);
            ChimeraGenome genome = ChimeraGenomeStorage.read(pokemon);
            FusionMode mode = ChimeraOptions.mode(pokemon);
            long separate = separatePrice(player, pokemon);
            entries.add(new StationEntry(pokemon.getUuid(), mon, true, mode.ordinal(),
                    genome != null ? genome.rarity().id() : "", mon(parts.head()), mon(parts.body()), separate));
        }
        Source source = OPEN.get(player.getUUID());
        return new OpenStationPayload(entries, FusionService.hasRoomForBody(player),
                CobbleDollars.balance(player), free(player), source != null && source.lab != null, refresh);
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

    /** What separating this fusion costs the player: free, but 1,000,000 for a MissingNo. fusion (FusionPrice). */
    public static long separatePrice(ServerPlayer player, Pokemon fused) {
        return free(player) ? 0 : FusionPrice.separate(FusionCorruption.isCorrupted(fused));
    }

    /** Creative mode, or a server without CobbleDollars: fusing costs nothing. */
    private static boolean free(ServerPlayer player) {
        return player.getAbilities().instabuild || !CobbleDollars.available();
    }

    private static long price(ServerPlayer player, Pokemon head, Pokemon body, FusionMode mode,
                              ChimeraGenome genome) {
        if (free(player)) {
            return 0;
        }
        int total = 0;
        for (int stat : FusionSelection.preview(player, head, body, mode).baseStats()) {
            total += stat;
        }
        return FusionPrice.fuse(head, body, total, mode, genome);
    }

    /** Still at the Lab (or still carrying the injector or what has one built in)? */
    private static boolean sourceValid(ServerPlayer player) {
        Source source = OPEN.get(player.getUUID());
        if (source == null) {
            return false;
        }
        if (source.lab == null) {
            return source.carried.test(player);
        }
        return player.level().dimension() == source.dimension
                && player.level().isLoaded(source.lab)
                && player.level().getBlockState(source.lab).is(ModBlocks.CHIMERA_LAB.get())
                && player.distanceToSqr(source.lab.getCenter()) <= LAB_REACH_SQ;
    }

    /** Takes the price, or tells the player what's missing. */
    private static boolean pay(ServerPlayer player, long price) {
        if (CobbleDollars.charge(player, price)) {
            return true;
        }
        player.sendSystemMessage(Component.translatable("message.nimm_chimera.not_enough_money",
                FusionPrice.format(price), FusionPrice.format(CobbleDollars.balance(player)))
                .withStyle(net.minecraft.ChatFormatting.RED));
        return false;
    }

    // ---- Preview ----

    /**
     * The client asks again if no answer comes (FusionStationScreen.tick), so a request dropped by the rate limit is
     * only late. A pair that is gone gets the party as it is now; a pair that fails is written to the log.
     */
    public static void handlePreview(ServerPlayer player, StationPreviewRequestPayload request) {
        if (!OPEN.containsKey(player.getUUID()) || !allowPreview(player)) {
            return;
        }
        try {
            answerPreview(player, request);
        } catch (RuntimeException e) {
            Chimera.LOGGER.error("Chimera: couldn't make the Lab preview of {} + {} for {}", request.headId(),
                    request.bodyId(), player.getName().getString(), e);
        }
    }

    private static void answerPreview(ServerPlayer player, StationPreviewRequestPayload request) {
        Pair pair = resolve(player, request.headId(), request.bodyId(), request.refuse(), request.swapped(), true);
        if (pair == null) {
            refresh(player);
            return;
        }
        FusionPreview base = FusionSelection.preview(player, pair.head, pair.body);
        // Base Fusion: its own rules (BaseFusion) and the body in the head's colours (FusionAspects.COLOUR_MODE)
        boolean corrupts = FusionCorruption.corrupts(pair.head, pair.body);
        FusionPreview preview = corrupts ? base
                : FusionSelection.preview(player, pair.head, pair.body, FusionMode.BASE);
        ChimeraGenome genome = genomeFor(player, pair.head, pair.body);
        java.util.Set<String> aspects = new HashSet<>(base.model().getAspects());
        genome.addAspects(aspects);
        if (corrupts) {
            // The Lab locks the tier to Chaos and shows the corrupted look and name
            aspects.add(FusionCorruption.ASPECT);
            java.util.Set<String> colourAspects = new HashSet<>(base.model().getAspects());
            colourAspects.add(FusionAspects.COLOUR_MODE);
            colourAspects.add(FusionCorruption.ASPECT);
            net.minecraft.network.chat.Component name = net.minecraft.network.chat.Component.literal(
                    FusionCorruption.scramble(base.name().getString(), genome.seed()));
            preview = new FusionPreview(name, preview.types(), preview.level(), preview.baseStats(),
                    new RenderablePokemon(preview.model().getSpecies(), colourAspects, ItemStack.EMPTY),
                    preview.discovered());
        }
        FusionPreview chimera = new FusionPreview(corrupts ? preview.name() : base.name(), base.types(), base.level(),
                base.baseStats(),
                new RenderablePokemon(base.model().getSpecies(), aspects, ItemStack.EMPTY), base.discovered());
        List<String> allowed = new ArrayList<>();
        List<ElementalType> glitch = corrupts ? FusionCorruption.glitchOnly() : null;
        if (glitch != null) {
            // MissingNo.: always pure Glitch (Es), so the Lab shows that and offers no typing to pick
            List<net.minecraft.network.chat.Component> typeNames = List.of(glitch.get(0).getDisplayName());
            preview = new FusionPreview(preview.name(), typeNames, preview.level(), preview.baseStats(),
                    preview.model(), preview.discovered());
            chimera = new FusionPreview(chimera.name(), typeNames, chimera.level(), chimera.baseStats(),
                    chimera.model(), chimera.discovered());
        } else {
            for (ElementalType type : ChimeraOptions.allowedTypes(pair.head, pair.body)) {
                allowed.add(type.getName());
            }
        }
        long basePrice = price(player, pair.head, pair.body, FusionMode.BASE, null);
        long chimeraPrice = price(player, pair.head, pair.body, FusionMode.CHIMERA, genome);
        long chaosPrice = price(player, pair.head, pair.body, FusionMode.CHAOS, genome);
        if (request.refuse()) {
            basePrice = FusionPrice.refuse(basePrice);
            chimeraPrice = FusionPrice.refuse(chimeraPrice);
            chaosPrice = FusionPrice.refuse(chaosPrice);
        }
        ModNetworking.send(player, new StationPreviewPayload(request.requestId(), preview, chimera, allowed,
                genome.rarity().id(), basePrice, chimeraPrice, chaosPrice,
                ChimeraOptions.maxPicks(pair.head, pair.body)));
    }

    private static boolean allowPreview(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        long[] window = PREVIEW_WINDOW.computeIfAbsent(player.getUUID(), id -> new long[]{now, 0});
        if (now - window[0] >= 20 || now < window[0]) {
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
        if (!OPEN.containsKey(player.getUUID())) {
            return;
        }
        if (!sourceValid(player)) {
            player.sendSystemMessage(Component.translatable("message.nimm_chimera.station_gone"));
            forget(player);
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
        if (FusionCorruption.corrupts(head, body)) {
            mode = FusionMode.CHAOS; // MissingNo. only fuses in Chaos (Es), whatever the client sent
        }
        // Only types of the two parts; anything else (a cheating client) falls back to the calculated typing
        List<String> types = FusionCorruption.corrupts(head, body) ? List.of() // pure Glitch anyway
                : ChimeraOptions.validTypes(head, body, action.primaryType(), action.secondaryType(),
                action.tertiaryType());
        return new FusionService.Options(mode, types,
                mode.genetic() ? genomeFor(player, head, body) : null);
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
        if (FusionSelection.soulless(player, head, body) || FusionSelection.changingForm(player, head, body)) {
            return;
        }
        FusionService.Options options = options(player, action, head, body);
        long price = price(player, head, body, options.mode(), options.genome());
        if (!pay(player, price)) {
            return;
        }
        options = options.withPaid(price);
        FusionService.Options paidOptions = options;
        labFx(player, de.nimmerland.chimera.network.LabFxPayload.FUSE);
        // The screen closes for the animation: the station is done until the injector is used again
        forget(player);
        boolean natureFromBody = action.natureFromBody();
        boolean abilityFromBody = action.abilityFromBody();
        if (FusionWorldAnimation.canPlay(player, head, body)) {
            UUID headId = head.getUuid();
            UUID bodyId = body.getUuid();
            FusionWorldAnimation.start(player, head, body, () -> FusionSelection.fuseAfterAnimation(player, headId,
                    bodyId, natureFromBody, abilityFromBody, paidOptions));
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
        if (FusionSelection.soulless(player, pair.head, pair.body)
                || FusionSelection.changingForm(player, pair.fused)) {
            return;
        }
        FusionService.Options options = options(player, action, pair.head, pair.body);
        if (!pay(player, FusionPrice.refuse(price(player, pair.head, pair.body, options.mode(), options.genome())))) {
            return;
        }
        labFx(player, de.nimmerland.chimera.network.LabFxPayload.FUSE);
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
        if (!pay(player, separatePrice(player, fused))) {
            return;
        }
        Component fusedName = fused.getDisplayName(false);
        labFx(player, de.nimmerland.chimera.network.LabFxPayload.SEPARATE);
        FusionService.unfuse(player, fused, parts);
        player.sendSystemMessage(Component.translatable("message.fusionmon.unfused", fusedName));
        // The station stays open with the new party
        refresh(player);
    }
}
