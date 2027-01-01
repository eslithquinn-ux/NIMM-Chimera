/*
 * NIMM Chimera - Chimera Lab screen. Licensed under the MIT license (see LICENSE).
 * Look: dark alchemy on the Nimmerland night sky (ChimeraUi); all code, drawing and textures are Chimera's own.
 */
package de.nimmerland.chimera.client.screen;

import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.api.types.ElementalTypes;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import de.nimmerland.chimera.client.ClientNet;
import de.nimmerland.chimera.fusion.FusionSouls;
import de.nimmerland.chimera.genetics.FusionMode;
import de.nimmerland.chimera.network.FusionPartView;
import de.nimmerland.chimera.network.FusionPreview;
import de.nimmerland.chimera.network.OpenStationPayload;
import de.nimmerland.chimera.network.StationActionPayload;
import de.nimmerland.chimera.network.StationEntry;
import de.nimmerland.chimera.network.StationMon;
import de.nimmerland.chimera.network.StationPreviewPayload;
import de.nimmerland.chimera.network.StationPreviewRequestPayload;
import com.cobblemon.mod.common.api.gui.GuiUtilsKt;
import com.cobblemon.mod.common.api.pokemon.stats.Stat;
import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import com.cobblemon.mod.common.pokemon.RenderablePokemon;
import com.mojang.blaze3d.vertex.PoseStack;
import de.nimmerland.chimera.client.model.FusionGraft;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The Chimera Lab screen (also opened by the Fusion Injector), full screen in the "cyberpunk alchemy, holographic"
 * look (Holo): a nebula background, glass panels with neon edges, Minecraft's own font.
 *
 *  - left panel: the party with a head portrait each (like Cobblemon's party), Donor/Base buttons (Head/Body in
 *    Head/Body mode), Edit on fusions (separate or re-fuse)
 *  - centre: the donor and base as holograms on their own pads, the fusion big on a turning holographic
 *    transmutation circle; its name, level, types; Fuse (with the price on it), Swap, Cancel
 *  - right panel "Gene analysis": mode, genome rarity, which body part comes from which Pokémon, base stats of
 *    donor / base / fusion, typing, nature and ability
 *  - hover help: one small Jade-style box at the top, never over the models
 *
 * Client only shows and asks; the server checks every button again (and takes the Poke dollars). Previews are asked
 * once per selection and cached, so the screen sends nothing while you just look at it.
 */
public final class FusionStationScreen extends Screen {

    private List<StationEntry> entries;
    private boolean bodyRoom;
    private long balance;
    private boolean free;
    private boolean lab;

    /** A plain pair: party ids. */
    private UUID headId;
    private UUID bodyId;
    /** Or a fusion from the party (separate / re-fuse its own two parts). */
    private UUID fusionId;
    private boolean refuseSwapped;

    private FusionMode mode = FusionMode.CHIMERA;
    /** Chosen typing by type id; null = calculated. */
    private String primaryType;
    private String secondaryType;
    /** Third type (Es: three typings when the parts allow it, see ChimeraOptions.maxPicks). */
    private String tertiaryType;
    private boolean natureFromBody;
    private boolean abilityFromBody;

    private final Map<String, StationPreviewPayload> previews = new HashMap<>();
    /** The preview being waited for, when it was asked and how often (asked again if no answer comes). */
    private int requestedId = -1;
    private String requestedKey;
    private long requestedAt;
    private int attempts;
    private static final long RETRY_MS = 1200;
    private static final int MAX_ATTEMPTS = 6;
    /** The player chose nature or ability: the tier's usual pick no longer applies. */
    private boolean picked;
    private int nextRequest;

    private final ModelViewport headViewport = new ModelViewport().withoutFrame().withFit(1.3F);
    private final ModelViewport fusionViewport = new ModelViewport().withoutFrame().withFit(1.35F);
    private final ModelViewport bodyViewport = new ModelViewport().withoutFrame().withFit(1.3F);
    private final FloatingState headState = new FloatingState();
    private final FloatingState fusionState = new FloatingState();
    private final FloatingState bodyState = new FloatingState();
    /** Party portraits (the head, like Cobblemon's own party), one animation state per party Pokémon. */
    private final Map<UUID, FloatingState> portraits = new HashMap<>();
    /** Off only for lag tests (party portraits are the screen's main cost after the three big models). */
    static boolean drawPortraits = true;
    private ModelViewport dragging;

    // Layout (set in init), in GUI units. u = one unit of the 640 x 360 design; panels hug the screen edges and the
    // stage takes what is left in the middle (wide screens get a wider stage, not bigger panels)
    private float u;
    /** The same for heights: more than u in a window that is narrow and high, so that small text has room between its lines. */
    private float v;
    /** Wider panels where a unit is hardly more than a screen pixel: text can't get smaller there. 1 in normal windows. */
    private float roomy;
    private float oy;
    private float leftX;
    private float leftW;
    private float rightX;
    private float rightW;
    private float centerX;
    private float headCx;
    private float bodyCx;
    private float podY;
    private float circleY;
    private float podBox;
    private float fusionBox;
    /** Hover help of this frame (Jade-style box at the top): set while drawing, drawn last. */
    private Component hoverInfo;
    /** A refusal, shown big over the stage, until this time (Util.getMillis). */
    private Component notice;
    private long noticeUntil;
    private static final long NOTICE_MS = 5000;

    private boolean answered;
    /** The split animation is in front: leaving for it doesn't close the Lab on the server. */
    private boolean showingAnimation;
    /** Separate needs a second click ("Sure?"), so a misclick never splits a fusion. */
    private boolean separateArmed;

    public FusionStationScreen(OpenStationPayload payload) {
        super(Component.translatable(payload.lab() ? "block.nimm_chimera.chimera_lab"
                : "item.nimm_chimera.fusion_injector"));
        accept(payload);
    }

    /** New party from the server (after separating, or the party changed). Keeps the selection that still exists. */
    public void accept(OpenStationPayload payload) {
        entries = payload.entries();
        bodyRoom = payload.bodyRoom();
        balance = payload.balance();
        free = payload.free();
        lab = payload.lab();
        // Parts and ids of a fusion change when it is separated: previews are asked again
        previews.clear();
        if (find(headId) == null || isFusion(headId)) {
            headId = null;
        }
        if (find(bodyId) == null || isFusion(bodyId)) {
            bodyId = null;
        }
        if (fusionId != null && !isFusion(fusionId)) {
            fusionId = null;
        }
        if (minecraft != null) {
            rebuildWidgets();
            requestPreview();
        }
    }

    public void acceptPreview(StationPreviewPayload payload) {
        if (payload.requestId() == requestedId) {
            String key = requestedKey;
            requestedKey = null;
            requestedId = -1;
            attempts = 0;
            previews.put(key, payload);
            // Drop a picked type the new pair can't have
            if (primaryType != null && !payload.allowedTypes().contains(primaryType)) {
                primaryType = null;
                secondaryType = null;
            }
            if (secondaryType != null && !payload.allowedTypes().contains(secondaryType)) {
                secondaryType = null;
            }
            if (secondaryType == null || payload.maxTypes() < 3
                    || tertiaryType != null && !payload.allowedTypes().contains(tertiaryType)) {
                tertiaryType = null;
            }
            rebuildWidgets();
        }
    }

    // ---- Selection ----

    private StationEntry find(UUID id) {
        if (id == null) {
            return null;
        }
        for (StationEntry entry : entries) {
            if (entry.id().equals(id)) {
                return entry;
            }
        }
        return null;
    }

    private boolean isFusion(UUID id) {
        StationEntry entry = find(id);
        return entry != null && entry.fusion();
    }

    private StationEntry selectedFusion() {
        return fusionId != null ? find(fusionId) : null;
    }

    private StationMon headMon() {
        StationEntry fusion = selectedFusion();
        if (fusion != null) {
            return refuseSwapped ? fusion.body() : fusion.head();
        }
        StationEntry entry = find(headId);
        return entry != null ? entry.mon() : null;
    }

    private StationMon bodyMon() {
        StationEntry fusion = selectedFusion();
        if (fusion != null) {
            return refuseSwapped ? fusion.head() : fusion.body();
        }
        StationEntry entry = find(bodyId);
        return entry != null ? entry.mon() : null;
    }

    private String pairKey() {
        if (fusionId != null) {
            return fusionId + (refuseSwapped ? "/s" : "/n");
        }
        return headId != null && bodyId != null ? headId + ">" + bodyId : null;
    }

    private StationPreviewPayload preview() {
        String key = pairKey();
        return key != null ? previews.get(key) : null;
    }

    private void requestPreview() {
        String key = pairKey();
        if (key == null || previews.containsKey(key)) {
            requestedKey = null;
            return;
        }
        long now = Util.getMillis();
        if (key.equals(requestedKey)) {
            if (now - requestedAt < RETRY_MS || attempts >= MAX_ATTEMPTS) {
                return;
            }
        } else {
            attempts = 0;
        }
        if (++attempts == MAX_ATTEMPTS) {
            notice = Component.translatable("gui.nimm_chimera.station.no_answer");
            noticeUntil = now + NOTICE_MS;
        }
        int id = nextRequest++;
        requestedId = id;
        requestedKey = key;
        requestedAt = now;
        UUID none = new UUID(0, 0);
        ClientNet.send(fusionId != null
                ? new StationPreviewRequestPayload(id, fusionId, none, true, refuseSwapped)
                : new StationPreviewRequestPayload(id, headId, bodyId, false, false));
    }

    /** No answer (the server was busy, or many pairs were tried quickly): ask again instead of "Loading" forever. */
    @Override
    public void tick() {
        super.tick();
        if (requestedKey != null && Util.getMillis() - requestedAt >= RETRY_MS) {
            requestPreview();
        }
    }

    /** A Base Fusion is its body going on, so nature and ability start there; the other tiers start at the head. */
    private void usualPicks() {
        if (!picked) {
            natureFromBody = mode == FusionMode.BASE;
            abilityFromBody = mode == FusionMode.BASE;
        }
    }

    private void selectionChanged() {
        separateArmed = false;
        picked = false;
        requestedKey = null;
        usualPicks();
        headViewport.reset();
        bodyViewport.reset();
        fusionViewport.reset();
        requestPreview();
        rebuildWidgets();
    }

    /** True, and a box over the stage says why, if one of these can't be fused (the server checks it too). */
    private boolean soulless(StationMon... mons) {
        for (StationMon mon : mons) {
            if (mon != null && FusionSouls.isSoullessTyping(mon.typeIds())) {
                notice = Component.translatable(FusionSouls.refusal());
                noticeUntil = Util.getMillis() + NOTICE_MS;
                return true;
            }
        }
        return false;
    }

    private void pickHead(UUID id) {
        if (soulless(find(id).mon())) {
            return;
        }
        fusionId = null;
        if (id.equals(bodyId)) {
            bodyId = headId;
        }
        headId = id;
        selectionChanged();
    }

    private void pickBody(UUID id) {
        if (soulless(find(id).mon())) {
            return;
        }
        fusionId = null;
        if (id.equals(headId)) {
            headId = bodyId;
        }
        bodyId = id;
        selectionChanged();
    }

    private void pickFusion(StationEntry entry) {
        fusionId = entry.id();
        refuseSwapped = false;
        mode = FusionMode.byOrdinal(entry.mode());
        primaryType = null;
        secondaryType = null;
        tertiaryType = null;
        selectionChanged();
    }

    private void swap() {
        if (fusionId != null) {
            refuseSwapped = !refuseSwapped;
        } else {
            UUID old = headId;
            headId = bodyId;
            bodyId = old;
        }
        boolean nature = natureFromBody;
        boolean ability = abilityFromBody;
        boolean chosen = picked;
        selectionChanged();
        if (chosen || mode != FusionMode.BASE) {
            // Nature and ability stay with the Pokémon they came from
            natureFromBody = !nature;
            abilityFromBody = !ability;
            picked = chosen;
        }
        rebuildWidgets();
    }

    // ---- Layout and widgets ----

    /** Design units (640 x 360) to GUI y. */
    private float y(float design) {
        return oy + design * v;
    }

    @Override
    protected void init() {
        showingAnimation = false;
        u = Math.min(width / 640F, height / 360F);
        v = Math.min(height / 360F, 1.35F * u);
        oy = (height - 360 * v) / 2;
        Holo.textScale = textScale();
        roomy = Math.max(1F, Math.min(1.3F, 1.3F * Holo.px() / u));
        float m = 8 * u;
        leftX = m;
        leftW = 127 * u * roomy;
        rightW = 173 * u * (1 + (roomy - 1) * 0.7F);
        rightX = width - m - rightW;
        float stageL = leftX + leftW;
        centerX = (stageL + rightX) / 2;
        float offset = Math.min(118 * u, (rightX - stageL) / 2 - 42 * u);
        headCx = centerX - offset;
        bodyCx = centerX + offset;
        podY = y(140);
        circleY = y(238);
        podBox = 80 * u;
        fusionBox = (150 - 40 * (roomy - 1) / 0.3F) * u;

        addRenderableWidget(new HoloButton(width - m - 15 * u, y(14), 14 * u, 14 * u, Component.literal("X"),
                HoloButton.Style.CLOSE, button -> onClose())
                .info(Component.translatable("gui.fusionmon.confirm.cancel")));
        initParty();
        initOptions();
        initActions();
    }

    /**
     * The text shrinks with the layout, or it runs out of its boxes in a small window with a big GUI scale. It stops
     * at one screen pixel per font pixel, the smallest that can be read.
     */
    private float textScale() {
        return Math.max(Math.min(0.7F, Holo.px()), Math.min(1.25F, u));
    }

    private String role(boolean body) {
        // Es: no "Head/Body" any more, every tier says Donor and Base
        return Component.translatable(body ? "gui.nimm_chimera.role.base" : "gui.nimm_chimera.role.donor").getString();
    }

    private Component roleInfo(boolean body) {
        return Component.translatable("gui.nimm_chimera.role." + (body ? "base" : "donor") + ".tip_" + modeId());
    }

    private float cardY(int index) {
        return y(63 + index * 41.5F);
    }

    private float cardH() {
        return 37.5F * v;
    }

    private void initParty() {
        float x = leftX + 7 * u;
        float w = leftW - 14 * u;
        float bw = 28 * u * roomy;
        float bh = 13 * v;
        for (int i = 0; i < entries.size() && i < 6; i++) {
            StationEntry entry = entries.get(i);
            float y = cardY(i);
            float bx = x + w - bw - 4 * u;
            if (entry.fusion()) {
                addRenderableWidget(new HoloButton(bx, y + (cardH() - bh) / 2, bw, bh,
                        Component.translatable("gui.nimm_chimera.station.open_fusion"), HoloButton.Style.PICK,
                        button -> pickFusion(entry))
                        .accent(Holo.GOLD)
                        .selected(entry.id().equals(fusionId))
                        .info(Component.translatable("gui.nimm_chimera.station.open_fusion.tip")));
            } else {
                addRenderableWidget(new HoloButton(bx, y + cardH() / 2 - bh - 1.5F * u, bw, bh,
                        Component.literal(role(false)), HoloButton.Style.PICK, button -> pickHead(entry.id()))
                        .accent(Holo.VIOLET)
                        .selected(fusionId == null && entry.id().equals(headId))
                        .info(roleInfo(false)));
                addRenderableWidget(new HoloButton(bx, y + cardH() / 2 + 1.5F * u, bw, bh,
                        Component.literal(role(true)), HoloButton.Style.PICK, button -> pickBody(entry.id()))
                        .accent(Holo.BLUE)
                        .selected(fusionId == null && entry.id().equals(bodyId))
                        .info(roleInfo(true)));
            }
        }
    }

    private void initOptions() {
        float x0 = rightX + 9 * u;
        float xw = rightW - 18 * u;
        boolean ready = headMon() != null && bodyMon() != null;

        // Mode: Es's three tiers, Base / Chimera / Chaos
        float third = (xw - 6 * u) / 3;
        float half = (xw - 3 * u) / 2;
        FusionMode[] tiers = {FusionMode.BASE, FusionMode.CHIMERA, FusionMode.CHAOS};
        // MissingNo. only fuses in Chaos (Es): the other tiers lock (the server enforces it too)
        StationPreviewPayload pairPreview = ready ? preview() : null;
        boolean corrupt = pairPreview != null && pairPreview.chimeraPreview().model().getAspects()
                .contains(de.nimmerland.chimera.fusion.FusionCorruption.ASPECT);
        if (corrupt) {
            mode = FusionMode.CHAOS;
            usualPicks();
        }
        for (int i = 0; i < tiers.length; i++) {
            FusionMode tier = tiers[i];
            String id = modeId(tier);
            boolean locked = corrupt && tier != FusionMode.CHAOS;
            addRenderableWidget(new HoloButton(x0 + i * (third + 3 * u), y(70), third, 13 * v,
                    Component.translatable("gui.nimm_chimera.station.mode." + id + ".short_label"),
                    HoloButton.Style.GHOST, button -> {
                        mode = tier;
                        usualPicks();
                        rebuildWidgets();
                    })
                    .accent(tierColor(tier))
                    .selected(mode == tier)
                    .enabled(!locked)
                    .info(Component.translatable(corrupt ? "gui.nimm_chimera.station.mode.corrupted.tip"
                            : "gui.nimm_chimera.station.mode." + id + ".tip")));
        }

        // Typing, nature, ability: four fields, 2 x 2
        StationPreviewPayload preview = preview();
        List<String> allowed = preview != null ? preview.allowedTypes() : List.of();
        StationMon head = headMon();
        StationMon body = bodyMon();
        StationMon natureSource = natureFromBody ? body : head;
        StationMon abilitySource = abilityFromBody ? body : head;
        float fh = 19 * v;
        float r1 = y(269.5F);
        float r2 = y(290.5F);
        // Typing: two fields, or three when the parts allow a third type
        boolean three = preview != null && preview.maxTypes() >= 3;
        float tw = three ? third : half;
        float ts = tw + 3 * u;
        addRenderableWidget(new HoloButton(x0, r1, tw, fh, primaryType != null ? typeName(primaryType)
                : Component.translatable("gui.nimm_chimera.station.type.auto"), HoloButton.Style.FIELD, button -> {
                    primaryType = cycle(allowed, primaryType, null, true);
                    if (primaryType == null || primaryType.equals(secondaryType)) {
                        secondaryType = null;
                    }
                    if (secondaryType == null || primaryType.equals(tertiaryType)) {
                        tertiaryType = null;
                    }
                    rebuildWidgets();
                })
                .label(Component.translatable("gui.nimm_chimera.station.type1.label").getString())
                .enabled(ready && !allowed.isEmpty())
                .info(Component.translatable("gui.nimm_chimera.station.type.tip")));
        addRenderableWidget(new HoloButton(x0 + ts, r1, tw, fh, secondaryType != null
                ? typeName(secondaryType) : Component.translatable("gui.nimm_chimera.station.type.none"),
                HoloButton.Style.FIELD, button -> {
                    secondaryType = cycle(allowed, secondaryType, primaryType, true);
                    if (secondaryType == null || secondaryType.equals(tertiaryType)) {
                        tertiaryType = null;
                    }
                    rebuildWidgets();
                })
                .label(Component.translatable("gui.nimm_chimera.station.type2.label").getString())
                .enabled(ready && primaryType != null && allowed.size() > 1)
                .info(Component.translatable("gui.nimm_chimera.station.type2.tip")));
        if (three) {
            addRenderableWidget(new HoloButton(x0 + 2 * ts, r1, tw, fh, tertiaryType != null
                    ? typeName(tertiaryType) : Component.translatable("gui.nimm_chimera.station.type.none"),
                    HoloButton.Style.FIELD, button -> {
                        tertiaryType = cycle3(allowed, tertiaryType, primaryType, secondaryType);
                        rebuildWidgets();
                    })
                    .label(Component.translatable("gui.nimm_chimera.station.type3.label").getString())
                    .enabled(ready && secondaryType != null && allowed.size() > 2)
                    .info(Component.translatable("gui.nimm_chimera.station.type3.tip")));
        }
        addRenderableWidget(new HoloButton(x0, r2, half, fh, natureSource != null ? natureSource.nature()
                : Component.literal("-"), HoloButton.Style.FIELD, button -> {
                    natureFromBody = !natureFromBody;
                    picked = true;
                    rebuildWidgets();
                })
                .label(Component.translatable("gui.fusionmon.confirm.nature").getString())
                .tag(role(natureFromBody), natureFromBody ? Holo.BLUE : Holo.VIOLET)
                .enabled(ready)
                .info(natureSource != null ? Component.translatable("gui.nimm_chimera.station.nature.tip",
                        natureSource.natureEffect()) : null));
        addRenderableWidget(new HoloButton(x0 + half + 3 * u, r2, half, fh, abilitySource != null
                ? abilitySource.ability() : Component.literal("-"), HoloButton.Style.FIELD, button -> {
                    abilityFromBody = !abilityFromBody;
                    picked = true;
                    rebuildWidgets();
                })
                .label(Component.translatable("gui.nimm_chimera.station.ability.label").getString())
                .tag(role(abilityFromBody), abilityFromBody ? Holo.BLUE : Holo.VIOLET)
                .enabled(ready)
                .info(abilitySource != null ? abilitySource.abilityDescription() : null));
    }

    /** What the main button would cost right now (0 = free); -1 while the price isn't known yet. */
    private long price() {
        StationPreviewPayload preview = preview();
        if (free) {
            return 0;
        }
        if (preview == null) {
            return -1;
        }
        return switch (mode) {
            case BASE -> preview.priceBase();
            case CHIMERA -> preview.priceChimera();
            case CHAOS -> preview.priceChaos();
        };
    }

    private boolean canPay(long price) {
        return free || price >= 0 && balance >= price;
    }

    private String priceLine(long price) {
        if (price < 0) {
            return "…";
        }
        if (!canPay(price)) {
            return Component.translatable("gui.nimm_chimera.station.too_expensive").getString();
        }
        return Component.translatable("gui.nimm_chimera.station.cost", priceText(price)).getString();
    }

    private void initActions() {
        float by = y(308);
        float bh = 28 * v;
        float pw = 104 * u;
        float gw = 48 * u;
        float gh = 15 * v;
        float gy = by + (bh - gh) / 2;
        float gap = 5 * u;
        StationEntry fusion = selectedFusion();
        boolean ready = headMon() != null && bodyMon() != null && preview() != null;
        long price = price();
        int priceColor = canPay(price) ? Holo.INK : 0xFF7A0A3A;

        HoloButton swap = new HoloButton(centerX - pw / 2 - gap - gw, gy, gw, gh,
                Component.translatable("gui.fusionmon.confirm.swap"), HoloButton.Style.GHOST, button -> swap())
                .enabled(headMon() != null && bodyMon() != null)
                .info(Component.translatable(mode.genetic() ? "gui.nimm_chimera.station.swap.tip_chimera"
                        : "gui.nimm_chimera.station.swap.tip"));
        HoloButton cancel = new HoloButton(centerX + pw / 2 + gap, gy, gw, gh,
                Component.translatable("gui.fusionmon.confirm.cancel"), HoloButton.Style.GHOST, button -> onClose());
        if (fusion == null) {
            addRenderableWidget(swap);
            addRenderableWidget(new HoloButton(centerX - pw / 2, by, pw, bh,
                    Component.translatable("gui.nimm_chimera.station.fuse_now"), HoloButton.Style.PRIMARY, button -> {
                        FusionAnimationScreen.await(new FusionAnimationScreen(view(headMon()), view(bodyMon()),
                                fusionView()));
                        send(StationActionPayload.Action.FUSE, headId, bodyId, false);
                        answered = true;
                        onClose();
                    })
                    .sub(ready ? priceLine(price) : null, priceColor)
                    .enabled(ready && canPay(price))
                    .info(Component.translatable(canPay(price) ? "gui.nimm_chimera.station.fuse.tip"
                            : "gui.nimm_chimera.station.too_expensive")));
            addRenderableWidget(cancel);
            return;
        }
        // Editing a fusion: [Back][Swap]  [RE-FUSE]  [Separate][Cancel]
        addRenderableWidget(new HoloButton(centerX - pw / 2 - 2 * (gap + gw), gy, gw, gh,
                Component.translatable("gui.nimm_chimera.station.back"), HoloButton.Style.GHOST, button -> {
                    fusionId = null;
                    selectionChanged();
                }));
        addRenderableWidget(swap);
        addRenderableWidget(new HoloButton(centerX - pw / 2, by, pw, bh,
                Component.translatable("gui.nimm_chimera.station.refuse"), HoloButton.Style.PRIMARY, button -> {
                    if (soulless(headMon(), bodyMon())) {
                        return;
                    }
                    FusionAnimationScreen.await(new FusionAnimationScreen(view(headMon()), view(bodyMon()),
                            fusionView()));
                    send(StationActionPayload.Action.REFUSE, fusionId, fusionId, refuseSwapped);
                    answered = true;
                    onClose();
                })
                .sub(ready ? priceLine(price) : null, priceColor)
                .enabled(ready && canPay(price))
                .info(Component.translatable(canPay(price) ? "gui.nimm_chimera.station.refuse.tip"
                        : "gui.nimm_chimera.station.too_expensive")));
        long separatePrice = free ? 0 : fusion.separatePrice();
        addRenderableWidget(new HoloButton(centerX + pw / 2 + gap, gy, gw, gh, Component.translatable(separateArmed
                ? "gui.nimm_chimera.station.separate.sure_short" : "gui.nimm_chimera.station.separate"),
                HoloButton.Style.DANGER, button -> {
                    if (!separateArmed) {
                        separateArmed = true;
                        rebuildWidgets();
                        return;
                    }
                    separateArmed = false;
                    StationEntry splitting = selectedFusion();
                    send(StationActionPayload.Action.SEPARATE, fusionId, fusionId, false);
                    if (splitting != null && minecraft != null) {
                        // the Lab stays open on the server: the animation returns here when it closes
                        showingAnimation = true;
                        minecraft.setScreen(FusionAnimationScreen.split(splitting.head().view(),
                                splitting.body().view(), splitting.mon().view(), this));
                    }
                    fusionId = null;
                    rebuildWidgets();
                })
                .selected(separateArmed)
                .enabled(bodyRoom && canPay(separatePrice))
                .info(bodyRoom ? Component.translatable(separateArmed ? "gui.nimm_chimera.station.separate.sure"
                        : "gui.nimm_chimera.station.separate.cost", priceText(separatePrice))
                        : Component.translatable("gui.nimm_chimera.station.no_room")));
        cancel.setX(Math.round(centerX + pw / 2 + 2 * gap + gw));
        addRenderableWidget(cancel);
    }

    private Component priceText(long price) {
        if (free || price == 0) {
            return Component.translatable("gui.nimm_chimera.station.free");
        }
        return Component.literal(String.format(Locale.ROOT, "%,d", price));
    }

    private void send(StationActionPayload.Action action, UUID head, UUID body, boolean swapped) {
        ClientNet.send(new StationActionPayload(action, head, body, swapped, mode.ordinal(),
                primaryType != null ? primaryType : "", secondaryType != null ? secondaryType : "",
                tertiaryType != null ? tertiaryType : "", natureFromBody, abilityFromBody));
    }

    // ---- Labels ----

    /** The next third type: none, then every allowed type that isn't one of the first two. */
    private static String cycle3(List<String> allowed, String current, String first, String second) {
        List<String> options = new ArrayList<>();
        options.add(null);
        for (String type : allowed) {
            if (!type.equals(first) && !type.equals(second)) {
                options.add(type);
            }
        }
        int index = options.indexOf(current);
        return options.get((index + 1) % options.size());
    }

    private static String cycle(List<String> allowed, String current, String skip, boolean withNone) {
        List<String> options = new ArrayList<>();
        if (withNone) {
            options.add(null);
        }
        for (String type : allowed) {
            if (!type.equals(skip)) {
                options.add(type);
            }
        }
        int index = options.indexOf(current);
        return options.get((index + 1) % options.size());
    }

    private static Component typeName(String id) {
        ElementalType type = ElementalTypes.get(id);
        return type != null ? type.getDisplayName() : Component.literal(id);
    }

    private static int typeColor(String id) {
        ElementalType type = ElementalTypes.get(id);
        return type != null ? 0xFF000000 | type.getHue() : 0xFF8890B0;
    }

    private static FusionPartView view(StationMon mon) {
        return mon != null ? mon.view() : null;
    }

    private FusionPreview modePreview() {
        StationPreviewPayload payload = preview();
        if (payload == null) {
            return null;
        }
        return switch (mode) {
            case BASE -> payload.preview();
            case CHAOS -> payload.chimeraPreview();
            case CHIMERA -> mergePreview(payload);
        };
    }

    private StationPreviewPayload mergedFrom;
    private FusionPreview merged;

    /** The Chimera Fusion look: the genome preview plus the merge aspect (made once per preview). */
    private FusionPreview mergePreview(StationPreviewPayload payload) {
        if (mergedFrom != payload) {
            FusionPreview genetic = payload.chimeraPreview();
            java.util.Set<String> aspects = new java.util.HashSet<>(genetic.model().getAspects());
            aspects.add(de.nimmerland.chimera.fusion.FusionAspects.MERGE_MODE);
            merged = new FusionPreview(genetic.name(), genetic.types(), genetic.level(), genetic.baseStats(),
                    new com.cobblemon.mod.common.pokemon.RenderablePokemon(genetic.model().getSpecies(), aspects,
                            net.minecraft.world.item.ItemStack.EMPTY), genetic.discovered());
            mergedFrom = payload;
        }
        return merged;
    }

    private String modeId() {
        return modeId(mode);
    }

    static String modeId(FusionMode mode) {
        return switch (mode) {
            case BASE -> "base";
            case CHIMERA -> "chimera";
            case CHAOS -> "chaos";
        };
    }

    /** Lab colours per tier: Base mint, Chimera lavender, Chaos rose. */
    static int tierColor(FusionMode mode) {
        return switch (mode) {
            case BASE -> Holo.MINT;
            case CHIMERA -> Holo.VIOLET;
            case CHAOS -> Holo.ROSE;
        };
    }

    /** The fusion as the chosen mode and typing will make it. */
    private FusionPartView fusionView() {
        FusionPreview preview = modePreview();
        if (preview == null) {
            return null;
        }
        List<Component> types = preview.types();
        if (primaryType != null) {
            types = new ArrayList<>();
            for (String id : fusionTypeIds()) {
                types.add(typeName(id));
            }
        }
        return new FusionPartView(preview.name(), preview.level(), types, preview.model());
    }

    /** Type ids shown on the fusion's chips: the picked typing, or the preview's (by name, from the parts). */
    private List<String> fusionTypeIds() {
        List<String> ids = new ArrayList<>();
        FusionPreview preview = modePreview();
        if (primaryType != null) {
            ids.add(primaryType);
            if (secondaryType != null) {
                ids.add(secondaryType);
            }
            if (tertiaryType != null) {
                ids.add(tertiaryType);
            }
            // Exclusive types (Soul...) always come along: the preview's types that can't be picked
            StationPreviewPayload payload = preview();
            if (preview != null && payload != null) {
                for (String id : idsOf(preview.types())) {
                    if (!payload.allowedTypes().contains(id) && !ids.contains(id)) {
                        ids.add(id);
                    }
                }
            }
            return ids;
        }
        if (preview == null) {
            return ids;
        }
        ids.addAll(idsOf(preview.types()));
        return ids;
    }

    private static List<String> idsOf(List<Component> names) {
        List<String> ids = new ArrayList<>();
        for (Component name : names) {
            String match = null;
            for (ElementalType type : ElementalTypes.all()) {
                if (type.getDisplayName().getString().equals(name.getString())) {
                    match = type.getName();
                    break;
                }
            }
            ids.add(match != null ? match : name.getString());
        }
        return ids;
    }

    private static int rarityColor(String rarity) {
        return switch (rarity) {
            case "uncommon" -> Holo.MINT;
            case "rare" -> 0xFF6EB4FF;
            case "epic" -> Holo.VIOLET;
            case "legendary" -> Holo.GOLD;
            default -> Holo.SOFT;
        };
    }

    private static int rarityLevel(String rarity) {
        return switch (rarity) {
            case "uncommon" -> 2;
            case "rare" -> 3;
            case "epic" -> 4;
            case "legendary" -> 5;
            default -> 1;
        };
    }

    /** Base stats of a part's species and form, as Cobblemon has them on the client (HP, Atk, Def, SpA, SpD, Spe). */
    private static int[] baseStats(StationMon mon) {
        int[] out = new int[6];
        if (mon == null) {
            return out;
        }
        try {
            Map<Stat, Integer> stats = mon.view().model().getForm().getBaseStats();
            Stat[] order = {Stats.HP, Stats.ATTACK, Stats.DEFENCE, Stats.SPECIAL_ATTACK, Stats.SPECIAL_DEFENCE,
                    Stats.SPEED};
            for (int i = 0; i < 6; i++) {
                out[i] = stats.getOrDefault(order[i], 0);
            }
        } catch (RuntimeException ignored) {
            // a species without synced stats: bars stay empty
        }
        return out;
    }

    // ---- Drawing ----

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Holo.textScale = textScale();
        Holo.background(g, width, height);
        float m = 8 * u;
        float right = width - m;

        // Top bar: sigil, title, subtitle; Poke dollars on the right
        float lx = leftX + 15 * u;
        float ly = y(21);
        long now = System.currentTimeMillis();
        Holo.stroke(g, Holo.hexagon(lx, ly, 10 * u, 30), true, 0.9F, Holo.FRAME, 2F);
        Holo.stroke(g, Holo.hexagon(lx, ly, 6.5F * u, now / 40F % 360), true, 0.6F, Holo.VIOLET, 0);
        Holo.stroke(g, Holo.ellipse(lx, ly, 3 * u, 3 * u, 16), true, 0.6F, Holo.GOLD, 1F);
        Holo.draw(g, font, title.getString(), Holo.TITLE, leftX + 32 * u, y(9), Holo.GOLD, 1.5F, -1);
        Holo.draw(g, font, Component.translatable("gui.nimm_chimera.station.subtitle").getString(), Holo.XS,
                leftX + 33 * u, y(9) + Holo.height(Holo.TITLE) + 2, Holo.SOFT, 1.2F, -1);
        Holo.line(g, m, y(39), right, y(39), Holo.px(), Holo.alpha(Holo.FRAME, 0.2F), 0);
        for (float dx : new float[] {m, leftX + leftW, rightX, right}) {
            Holo.fill(g, Holo.diamond(dx, y(39), 1.5F * u), Holo.FRAME);
        }
        String money = free ? Component.translatable("gui.nimm_chimera.station.free_mode").getString()
                : balance == Long.MAX_VALUE ? null : String.format(Locale.ROOT, "%,d", balance);
        if (money != null) {
            float label = Holo.width(font, Component.translatable("gui.nimm_chimera.station.dollars").getString(),
                    Holo.XS, 0.6F);
            float cw = Math.max(70 * u, Math.max(label, Holo.width(font, money, Holo.M, 0.5F)) + 27 * u);
            float cx = right - 20 * u - cw;
            Holo.panel(g, cx, y(8), cw, 25 * v, 4 * u, 2 | 8, Holo.GOLD);
            if (free) {
                Holo.draw(g, font, money, Holo.SB, cx + cw / 2, y(8) + (25 * v - Holo.height(Holo.SB)) / 2,
                        Holo.MINT, 0.8F, 0);
            } else {
                Holo.coin(g, cx + 10 * u, y(20.5F), 4.5F * u);
                Holo.draw(g, font, Component.translatable("gui.nimm_chimera.station.dollars").getString(), Holo.XS,
                        cx + 19 * u, y(12), Holo.DIM, 0.6F, -1);
                Holo.draw(g, font, money, Holo.M, cx + 19 * u, y(12) + Holo.height(Holo.XS) + 2 * u, Holo.GOLD, 0.3F,
                        -1);
            }
        }

        // Panels
        Holo.panel(g, leftX, y(47), leftW, 268 * v, 6 * u, 2 | 8, Holo.FRAME);
        Holo.header(g, font, leftX + 7 * u, y(53), leftW - 14 * u,
                Component.translatable("gui.nimm_chimera.station.party").getString(),
                Math.min(6, entries.size()) + " / 6", Holo.GOLD);
        Holo.panel(g, rightX, y(47), rightW, 268 * v, 6 * u, 1 | 4, Holo.FRAME);
        Holo.header(g, font, rightX + 9 * u, y(53), rightW - 18 * u,
                Component.translatable("gui.nimm_chimera.station.analysis").getString(),
                null, Holo.GOLD);

        renderStageBack(g);

        // Server name (text: also sends out the shapes drawn so far, before the widgets)
        Holo.draw(g, font, "Nimmerland SMP", Holo.XS, centerX, y(350), Holo.SOFT, 2.5F, 0);
    }

    /** Holographic pads, light cones, the transmutation circle and the links: everything behind the models. */
    private void renderStageBack(GuiGraphics g) {
        boolean ready = headMon() != null && bodyMon() != null;
        long now = System.currentTimeMillis();
        float spin = (float) ((now % 600000L) / 1000.0 * (ready ? 0.5 : 0.15));

        pad(g, headCx, podY, Holo.VIOLET, headMon() != null, spin);
        pad(g, bodyCx, podY, Holo.BLUE, bodyMon() != null, -spin);

        // links from the pads to the circle
        int segments = 24;
        for (int side = 0; side < 2; side++) {
            float sx = side == 0 ? headCx : bodyCx;
            int color = side == 0 ? Holo.VIOLET : Holo.BLUE;
            boolean lit = side == 0 ? headMon() != null : bodyMon() != null;
            float[] pts = new float[(segments + 1) * 2];
            for (int i = 0; i <= segments; i++) {
                float t = i / (float) segments;
                pts[i * 2] = sx + (centerX - sx) * t;
                pts[i * 2 + 1] = podY + 8 * u + (circleY - 12 * u - podY - 8 * u) * t
                        - (float) Math.sin(t * Math.PI) * 18 * u;
            }
            Holo.stroke(g, pts, false, Holo.px() * 1.5F, Holo.alpha(color, lit ? 0.6F : 0.2F), lit ? 1.5F : 0);
            if (lit) {
                // a pulse running down the link
                float t = (now % 1600L) / 1600F;
                int i = Math.min(segments, (int) (t * segments));
                Holo.fill(g, Holo.diamond(pts[i * 2], pts[i * 2 + 1], 1.8F * u), color);
            }
        }

        // the big circle, in perspective (ellipses), with a light cone rising from it
        float rx = 97 * u;
        float ry = 24 * u;
        int base = ready ? Holo.FRAME : Holo.alpha(Holo.FRAME, 0.5F);
        Holo.glow(g, centerX, circleY - 60 * u, 90 * u, 110 * u, ready ? 0x2A78C8FF : 0x1478C8FF);
        Holo.fill(g, new float[] {centerX - rx * 0.86F, circleY, centerX + rx * 0.86F, circleY,
                centerX + rx * 0.4F, circleY - 175 * u, centerX - rx * 0.4F, circleY - 175 * u},
                Holo.alpha(0xFF78C8FF, ready ? 0.12F : 0.05F), 0x0078C8FF, circleY, circleY - 175 * u, false);
        Holo.glow(g, centerX, circleY, rx * 0.8F, ry * 0.9F, ready ? 0x5550C8FF : 0x2850C8FF);
        Holo.stroke(g, Holo.ellipse(centerX, circleY, rx, ry, 72), true, 0.9F, base, 2.5F);
        Holo.stroke(g, Holo.ellipse(centerX, circleY, rx * 0.93F, ry * 0.93F, 72), true, Holo.px(),
                Holo.alpha(Holo.BLUE, 0.5F), 0);
        Holo.stroke(g, Holo.ellipse(centerX, circleY, rx * 0.78F, ry * 0.78F, 64), true, 0.7F,
                Holo.alpha(Holo.VIOLET, 0.85F), 1.5F);
        Holo.stroke(g, Holo.ellipse(centerX, circleY, rx * 0.55F, ry * 0.55F, 48), true, 0.6F,
                Holo.alpha(Holo.GOLD, 0.75F), 0);
        Holo.stroke(g, Holo.ellipse(centerX, circleY, rx * 0.3F, ry * 0.3F, 32), true, 0.6F,
                Holo.alpha(Holo.BLUE, 0.6F), 0);
        // two counter-turning triangles
        for (int k = 0; k < 2; k++) {
            float[] tri = new float[6];
            for (int i = 0; i < 3; i++) {
                double a = (k == 0 ? spin : -spin) + Math.PI / 2 + i * Math.PI * 2 / 3 + k * Math.PI;
                tri[i * 2] = centerX + (float) Math.cos(a) * rx * 0.78F;
                tri[i * 2 + 1] = circleY + (float) Math.sin(a) * ry * 0.78F;
            }
            Holo.stroke(g, tri, true, 0.6F, Holo.alpha(k == 0 ? Holo.BLUE : Holo.VIOLET, 0.7F), 1F);
        }
        // runes and nodes around the rim
        for (int i = 0; i < 24; i++) {
            double a = spin * 0.6 + i * Math.PI / 12;
            float x = centerX + (float) Math.cos(a) * rx * 0.865F;
            float yy = circleY + (float) Math.sin(a) * ry * 0.865F;
            boolean big = i % 3 == 0;
            Holo.fill(g, Holo.diamond(x, yy, (big ? 1.8F : 1.1F) * u), big ? Holo.GOLD : Holo.alpha(Holo.BLUE, 0.9F));
        }
        for (int i = 0; i < 6; i++) {
            double a = -spin * 0.4 + Math.PI / 6 + i * Math.PI / 3;
            float x = centerX + (float) Math.cos(a) * rx;
            float yy = circleY + (float) Math.sin(a) * ry;
            Holo.fill(g, Holo.hexagon(x, yy, 2.4F * u, 30), 0xFF080A18);
            Holo.stroke(g, Holo.hexagon(x, yy, 2.4F * u, 30), true, 0.5F, Holo.FRAME, 1.2F);
        }
    }

    private void pad(GuiGraphics g, float cx, float cy, int color, boolean lit, float spin) {
        float rx = 39 * u;
        float ry = 10 * u;
        Holo.fill(g, new float[] {cx - rx * 0.92F, cy, cx + rx * 0.92F, cy, cx + rx * 0.62F, cy - 80 * u,
                cx - rx * 0.62F, cy - 80 * u}, Holo.alpha(color, lit ? 0.12F : 0.04F), color & 0xFFFFFF, cy,
                cy - 80 * u, false);
        Holo.glow(g, cx, cy, rx * 0.85F, ry * 0.9F, Holo.alpha(color, lit ? 0.35F : 0.12F));
        Holo.stroke(g, Holo.ellipse(cx, cy, rx, ry, 48), true, 0.7F, Holo.alpha(color, lit ? 0.95F : 0.4F), 2F);
        Holo.stroke(g, Holo.ellipse(cx, cy, rx * 0.72F, ry * 0.72F, 40), true, Holo.px(),
                Holo.alpha(color, lit ? 0.5F : 0.2F), 0);
        for (int i = 0; i < 8; i++) {
            double a = spin + i * Math.PI / 4;
            Holo.fill(g, Holo.diamond(cx + (float) Math.cos(a) * rx * 0.86F, cy + (float) Math.sin(a) * ry * 0.86F,
                    0.9F * u), Holo.alpha(color, lit ? 0.9F : 0.3F));
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hoverInfo = null;
        super.render(g, mouseX, mouseY, partialTick);
        renderParty(g, mouseX, mouseY, partialTick);
        renderStage(g, mouseX, mouseY, partialTick);
        renderAnalysis(g, mouseX, mouseY);
        for (var child : children()) {
            if (child instanceof HoloButton button && button.isHovered() && button.info() != null) {
                hoverInfo = button.info();
            }
        }
        if (notice != null && Util.getMillis() >= noticeUntil) {
            notice = null;
        }
        if (notice != null) {
            renderInfo(g, notice, 1.25F, Holo.GOLD);
        } else {
            renderInfo(g, hoverInfo, 1, Holo.FRAME);
        }
    }

    private void renderParty(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float x = leftX + 7 * u;
        float w = leftW - 14 * u;
        float h = cardH();
        for (int i = 0; i < 6; i++) {
            float y = cardY(i);
            float[] shape = Holo.cut(x, y, w, h, 4 * u, 1 | 4);
            if (i >= entries.size()) {
                Holo.stroke(g, shape, true, Holo.px(), Holo.alpha(Holo.DIM, 0.35F), 0);
                Holo.draw(g, font, Component.translatable("gui.nimm_chimera.station.empty_slot").getString(),
                        Holo.XS, x + w / 2, y + (h - Holo.height(Holo.XS)) / 2, Holo.DIM, 1.2F, 0);
                continue;
            }
            StationEntry entry = entries.get(i);
            boolean asHead = fusionId == null && entry.id().equals(headId);
            boolean asBody = fusionId == null && entry.id().equals(bodyId);
            boolean edit = entry.id().equals(fusionId);
            int edge = asHead ? Holo.VIOLET : asBody ? Holo.BLUE : edit || entry.fusion() ? Holo.GOLD : Holo.EDGE;
            boolean lit = asHead || asBody || edit;
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
            Holo.fill(g, shape, lit ? Holo.alpha(edge, 0.16F) : hover ? 0xA0182046 : Holo.ROW);
            Holo.stroke(g, shape, true, Holo.px() * 1.5F, Holo.alpha(edge, lit ? 1F : 0.55F), lit ? 2F : 0);

            // head portrait in a hexagon
            float pr = 14 * u;
            float pcx = x + 4 * u + pr * 0.87F;
            float pcy = y + h / 2;
            float[] hex = Holo.hexagon(pcx, pcy, pr, 30);
            Holo.fill(g, hex, 0xE0080A18);
            if (drawPortraits) {
                portrait(g, entry, pcx, pcy, pr, partialTick, hover || lit);
            }
            Holo.stroke(g, hex, true, 0.6F, Holo.alpha(edge, lit ? 1F : 0.7F), lit ? 1.5F : 0);

            FusionPartView view = entry.mon().view();
            float tx = pcx + pr + 3 * u;
            float maxW = x + w - 28 * u * roomy - 8 * u - tx;
            String plain = view.name().getString();
            ResourceLocation face = Holo.width(font, plain, Holo.M, 0.5F) <= maxW ? Holo.M
                    : Holo.width(font, plain, Holo.SB, 0.5F) <= maxW ? Holo.SB : Holo.S;
            float ty = y + 5 * u;
            Holo.drawIn(g, font, plain, face, tx, ty, entry.fusion() ? Holo.GOLD : Holo.TEXT, 0.5F, -1, maxW);
            ty += Holo.height(Holo.M) + 2 * u;
            float lw = Holo.draw(g, font, Component.translatable("gui.fusionmon.level", view.level()).getString(),
                    Holo.XS, tx, ty, Holo.SOFT, 0.8F, -1);
            float dx = tx + lw + 4 * u;
            for (String id : entry.mon().typeIds()) {
                Holo.fill(g, Holo.diamond(dx, ty + Holo.height(Holo.XS) / 2, 2.2F * u), typeColor(id));
                dx += 6 * u;
            }
            if (entry.fusion() && entry.head() != null && entry.body() != null) {
                ty += Holo.height(Holo.XS) + 2 * u;
                String parts = entry.head().view().name().getString() + " + " + entry.body().view().name().getString();
                Holo.drawIn(g, font, parts, Holo.XS, tx, ty, Holo.alpha(Holo.GOLD, 0.8F), 0.4F, -1, maxW);
            }
        }
    }

    /** The party Pokémon's head, drawn the way Cobblemon's party overlay draws its portraits, clipped to the hex. */
    private void portrait(GuiGraphics g, StationEntry entry, float cx, float cy, float r, float partialTick,
                          boolean animate) {
        g.flush();
        RenderablePokemon model = entry.mon().view().model();
        FloatingState state = portraits.computeIfAbsent(entry.id(), id -> new FloatingState());
        state.setCurrentAspects(model.getAspects());
        float d = r * 1.6F;
        g.enableScissor(Math.round(cx - r * 0.87F), Math.round(cy - r), Math.round(cx + r * 0.87F),
                Math.round(cy + r * 0.8F));
        PoseStack pose = g.pose();
        pose.pushPose();
        float k = d / 21F;
        pose.translate(cx - d / 2 + 9.5F * k, cy - d / 2 - 12 * k, 100);
        pose.scale(k, k, k);
        try {
            GuiUtilsKt.drawPosablePortrait(model.getSpecies().getResourceIdentifier(), pose, 13F,
                    model.getForm().getBaseScale(), false, state, animate ? partialTick : 0F);
        } catch (RuntimeException e) {
            // a model that can't draw a portrait (broken addon model): the hexagon stays empty
        } finally {
            pose.popPose();
            g.disableScissor();
        }
    }

    private void renderStage(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        StationMon head = headMon();
        StationMon body = bodyMon();
        FusionPartView fusion = fusionView();
        StationPreviewPayload preview = preview();
        boolean hidden = preview != null && !preview.preview().discovered();
        boolean ready = head != null && body != null;

        viewer(g, headViewport, head != null ? head.view() : null, headState, headCx, podY - podBox / 2 + 2 * u,
                podBox, partialTick, false, Holo.VIOLET);
        viewer(g, bodyViewport, body != null ? body.view() : null, bodyState, bodyCx, podY - podBox / 2 + 2 * u,
                podBox, partialTick, false, Holo.BLUE);
        viewer(g, fusionViewport, fusion, fusionState, centerX, circleY - fusionBox / 2 + 4 * u, fusionBox,
                partialTick, hidden, Holo.MINT);

        // hologram scan line moving up and down over the fusion
        if (fusion != null) {
            float t = (System.currentTimeMillis() % 3000L) / 3000F;
            float sy = circleY - 10 * u - (float) (0.5 - 0.5 * Math.cos(t * Math.PI * 2)) * fusionBox * 0.9F;
            Holo.line(g, centerX - 70 * u, sy, centerX + 70 * u, sy, Holo.px(), Holo.alpha(Holo.BLUE, 0.35F), 2.5F);
        }

        // roles and names under the pads
        float ly = podY + 14 * u;
        Holo.draw(g, font, role(false), Holo.SB, headCx, ly, Holo.VIOLET, 2.5F, 0);
        Holo.draw(g, font, role(true), Holo.SB, bodyCx, ly, Holo.BLUE, 2.5F, 0);
        float ny = ly + Holo.height(Holo.SB) + 2 * u;
        if (head != null) {
            nameLevel(g, head.view(), headCx, ny);
        }
        if (body != null) {
            nameLevel(g, body.view(), bodyCx, ny);
        }
        if (inside(mouseX, mouseY, headCx - podBox / 2, podY - podBox, podBox, podBox + 24 * u)) {
            hoverInfo = roleInfo(false);
        } else if (inside(mouseX, mouseY, bodyCx - podBox / 2, podY - podBox, podBox, podBox + 24 * u)) {
            hoverInfo = roleInfo(true);
        }

        // fusion name, level, types
        float fy = y(268);
        if (fusion != null) {
            String name = hidden ? Component.translatable("gui.fusionmon.confirm.unknown").getString()
                    : fusion.name().getString();
            Holo.drawIn(g, font, name, Holo.HERO, centerX, fy, Holo.TEXT, 2.5F, 0,
                    (rightX - leftX - leftW) - 20 * u);
            Holo.draw(g, font, Component.translatable("gui.fusionmon.level", fusion.level()).getString(), Holo.XS,
                    centerX, fy + Holo.height(Holo.HERO) + 1, Holo.SOFT, 1.2F, 0);
            if (!hidden) {
                List<String> ids = fusionTypeIds();
                float cw = 40 * u;
                float total = ids.size() * cw + (ids.size() - 1) * 4 * u;
                float cx = centerX - total / 2 + cw / 2;
                for (String id : ids) {
                    Holo.chip(g, font, cx, y(293.5F), cw, 9 * u, typeName(id).getString(), typeColor(id));
                    cx += cw + 4 * u;
                }
            }
            if (inside(mouseX, mouseY, centerX - fusionBox / 2, circleY - fusionBox, fusionBox, fusionBox)) {
                hoverInfo = Component.translatable(hidden ? "gui.nimm_chimera.station.fusion.hidden_tip"
                        : "gui.nimm_chimera.station.fusion.tip");
            }
        } else {
            String hint = Component.translatable(ready ? "gui.nimm_chimera.station.loading"
                    : mode.genetic() ? "gui.nimm_chimera.station.pick_chimera"
                    : "gui.nimm_chimera.station.pick").getString();
            Holo.draw(g, font, hint, Holo.S, centerX, fy, Holo.SOFT, 1.2F, 0); // where the name will be, clear of the "?"
        }
    }

    /** Name and level under a pad, never wider than the room beside the fusion's box, so its model can't cover them. */
    private void nameLevel(GuiGraphics g, FusionPartView view, float cx, float y) {
        float room = 2 * ((bodyCx - headCx) / 2 - fusionBox / 2 - 2 * u);
        Holo.drawIn(g, font, view.name().getString(), Holo.S, cx, y, Holo.TEXT, 0.8F, 0, Math.max((roomy > 1.2F ? 74 : 40) * u, room));
        Holo.draw(g, font, Component.translatable("gui.fusionmon.level", view.level()).getString(), Holo.XS, cx,
                y + Holo.height(Holo.S) + 2 * u, Holo.SOFT, 0.8F, 0);
    }

    private void viewer(GuiGraphics g, ModelViewport viewport, FusionPartView view, FloatingState state, float cx,
                        float cy, float size, float partialTick, boolean silhouette, int color) {
        if (view == null) {
            float r = 10 * u;
            float yy = cy + size * 0.12F;
            Holo.stroke(g, Holo.hexagon(cx, yy, r, 30), true, 0.6F, Holo.alpha(color, 0.5F), 1.5F);
            Holo.draw(g, font, "?", Holo.L, cx, yy - Holo.height(Holo.L) / 2, Holo.alpha(color, 0.8F), 0, 0);
            return;
        }
        int box = Math.round(size);
        g.flush();
        viewport.render(g, view.model(), state, "", Math.round(cx - size / 2), Math.round(cy - size / 2), box,
                partialTick, null, null, silhouette);
    }

    private static final int MAX_ROWS = 6;

    private record PartRow(String part, int source, Component info) {
    }

    /**
     * Which body part comes from which Pokémon. Chimera: what the built graft really took from the donor (read from
     * FusionGraft's cache for the preview model, nothing extra is built); Head/Body: the base's model, the head's
     * colours.
     */
    private List<PartRow> partRows(StationMon head, StationMon body) {
        List<PartRow> rows = new ArrayList<>();
        String h = head.view().name().getString();
        String b = body.view().name().getString();
        if (mode == FusionMode.BASE) {
            rows.add(new PartRow(tr("gui.nimm_chimera.part.model"), 1,
                    Component.translatable("gui.nimm_chimera.part.model.tip", b)));
            rows.add(new PartRow(tr("gui.nimm_chimera.part.animations"), 1,
                    Component.translatable("gui.nimm_chimera.part.animations.tip", b)));
            rows.add(new PartRow(tr("gui.nimm_chimera.part.colours"), 0,
                    Component.translatable("gui.nimm_chimera.part.colours.head_tip", h, b)));
            return rows;
        }
        FusionGraft.Recipe recipe = FusionGraft.recipe(fusionState);
        if (recipe == null) {
            rows.add(new PartRow(tr("gui.nimm_chimera.part.body"), 1,
                    Component.translatable("gui.nimm_chimera.part.body.tip", b)));
            rows.add(new PartRow(tr("gui.nimm_chimera.part.colours"), 0,
                    Component.translatable("gui.nimm_chimera.part.colours.fallback_tip", h)));
            return rows;
        }
        rows.add(new PartRow(tr("gui.nimm_chimera.part.head"), recipe.head() ? 0 : 1,
                Component.translatable("gui.nimm_chimera.part.from_tip", recipe.head() ? h : b)));
        for (String part : recipe.parts()) {
            rows.add(new PartRow(partName(part), 0, Component.translatable("gui.nimm_chimera.part.donor_tip", h, b)));
        }
        rows.add(new PartRow(tr("gui.nimm_chimera.part.body"), 1,
                Component.translatable("gui.nimm_chimera.part.body.tip", b)));
        if (mode == FusionMode.CHIMERA) {
            rows.add(new PartRow(tr("gui.nimm_chimera.part.colours"), 0,
                    Component.translatable("gui.nimm_chimera.part.colours.head_tip", h, b)));
        } else {
            rows.add(new PartRow(tr("gui.nimm_chimera.part.colours"), 2,
                    Component.translatable("gui.nimm_chimera.part.colours.chimera_tip")));
        }
        return rows;
    }

    /** More rows than fit legibly: the donor's last parts share one row, its hover help lists them. */
    private static List<PartRow> shorten(List<PartRow> rows) {
        if (rows.size() <= MAX_ROWS) {
            return rows;
        }
        // head first, body and colours last: what lies between are the donor's parts
        int from = MAX_ROWS - 3;
        List<PartRow> out = new ArrayList<>(rows.subList(0, from));
        List<String> more = new ArrayList<>();
        for (PartRow row : rows.subList(from, rows.size() - 2)) {
            more.add(row.part());
        }
        out.add(new PartRow(I18n.get("gui.nimm_chimera.part.more", more.size()), 0,
                Component.literal(String.join(", ", more))));
        out.addAll(rows.subList(rows.size() - 2, rows.size()));
        return out;
    }

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }

    /** A part class from the bone names ("wing", "fin", "limbs") as words, own translations first. */
    private static String partName(String category) {
        if (category.startsWith(FusionGraft.CROWN)) {
            // A head feature on the base's own head: "Horns (head)"
            return I18n.get("gui.nimm_chimera.part.crown", partName(category.substring(FusionGraft.CROWN.length())));
        }
        String key = "gui.nimm_chimera.part." + category;
        if (I18n.exists(key)) {
            return I18n.get(key);
        }
        return category.replace('_', ' ');
    }

    private void renderAnalysis(GuiGraphics g, int mouseX, int mouseY) {
        float x0 = rightX + 9 * u;
        float xw = rightW - 18 * u;
        StationMon head = headMon();
        StationMon body = bodyMon();
        StationPreviewPayload preview = preview();
        boolean hidden = preview != null && !preview.preview().discovered();

        Holo.draw(g, font, tr("gui.nimm_chimera.station.mode"), Holo.XS, x0, y(61.5F), Holo.DIM, 1.2F, -1);

        // genome
        Holo.draw(g, font, tr("gui.nimm_chimera.station.genome_label"), Holo.XS, x0, y(85.5F), Holo.DIM, 1.2F, -1);
        float gy = y(85.5F) + Holo.height(Holo.XS) + 2 * u;
        if (mode.genetic()) {
            String rarity = preview != null ? preview.rarity() : null;
            int color = rarity != null ? rarityColor(rarity) : Holo.DIM;
            String word = rarity != null ? tr("gui.nimm_chimera.rarity." + rarity) : "—";
            float ww = Holo.draw(g, font, word, Holo.L, x0, gy, color, 1F, -1);
            int level = rarity != null ? rarityLevel(rarity) : 0;
            float dx = x0 + ww + 7 * u;
            for (int i = 0; i < 5; i++) {
                float[] d = Holo.diamond(dx + i * 7.5F * u, gy + Holo.height(Holo.L) / 2, 2.6F * u);
                if (i < level) {
                    Holo.fill(g, d, color);
                    Holo.stroke(g, d, true, Holo.px(), color, 1.2F);
                } else {
                    Holo.stroke(g, d, true, Holo.px() * 1.5F, Holo.alpha(color, 0.6F), 0);
                }
            }
            Holo.draw(g, font, tr("gui.nimm_chimera.station.genome_hint"), Holo.XS, x0,
                    gy + Holo.height(Holo.L) + 1.5F * u, Holo.SOFT, 0.6F, -1);
            if (inside(mouseX, mouseY, x0, gy, xw, Holo.height(Holo.L))) {
                hoverInfo = Component.translatable("gui.nimm_chimera.station.genome.tip");
            }
        } else {
            Holo.draw(g, font, tr("gui.nimm_chimera.station.colour_fusion"), Holo.L, x0, gy, Holo.VIOLET, 1F, -1);
            Holo.draw(g, font, tr("gui.nimm_chimera.station.mode.base.short"), Holo.XS, x0,
                    gy + Holo.height(Holo.L) + 1.5F * u, Holo.SOFT, 0.6F, -1);
        }

        // body parts
        Holo.divider(g, x0, y(113), xw, Holo.GOLD);
        Holo.draw(g, font, tr("gui.nimm_chimera.station.parts"), Holo.SB, x0, y(117), Holo.GOLD, 1.6F, -1);
        Holo.draw(g, font, tr("gui.nimm_chimera.station.from"), Holo.XS, x0 + xw, y(118), Holo.DIM, 1.2F, 1);
        if (head != null && body != null) {
            List<PartRow> rows = partRows(head, body);
            rows = shorten(rows);
            float step = Math.min(13 * v, 69 * v / rows.size());
            float rh = step - 2 * u;
            float ry = y(127);
            for (PartRow row : rows) {
                int color = row.source() == 0 ? Holo.VIOLET : row.source() == 1 ? Holo.BLUE : Holo.MINT;
                boolean hover = inside(mouseX, mouseY, x0, ry, xw, rh);
                Holo.fill(g, new float[] {x0, ry, x0 + xw, ry, x0 + xw, ry + rh, x0, ry + rh},
                        hover ? 0xB0182452 : Holo.ROW);
                Holo.line(g, x0 + 0.6F, ry, x0 + 0.6F, ry + rh, 1.2F, color, 1.5F);
                float ty = ry + (rh - Holo.height(Holo.SB)) / 2 + 0.3F;
                float pw = 76 * u * (1 + (roomy - 1) * 0.7F);
                float tw = Holo.drawIn(g, font, row.part(), Holo.S, x0 + 6 * u, ty, Holo.TEXT, 0.6F, -1,
                        xw - pw - 12 * u);
                // dotted leader to the source chip
                for (float dx = x0 + 9 * u + tw; dx < x0 + xw - pw - 4 * u; dx += 3 * u) {
                    Holo.fill(g, Holo.diamond(dx, ry + rh / 2, 0.4F * u), Holo.alpha(Holo.DIM, 0.7F));
                }
                String who = row.source() == 2 ? tr("gui.nimm_chimera.part.both")
                        : role(row.source() == 1) + " · " + (row.source() == 1 ? body : head).view().name()
                        .getString();
                if (row.source() != 2 && Holo.width(font, who, Holo.XS, 0.6F) > pw - 6 * u) {
                    who = (row.source() == 1 ? body : head).view().name().getString(); // the colour says which one it is
                }
                Holo.chip(g, font, x0 + xw - pw / 2 - 2 * u, ry + (rh - 8 * u) / 2, pw, 8 * u, who, color);
                if (hover) {
                    hoverInfo = row.info();
                }
                ry += step;
            }
        } else {
            float ty = y(150);
            StringBuilder line = new StringBuilder();
            for (String word : tr("gui.nimm_chimera.station.parts_empty").split(" ")) {
                if (!line.isEmpty() && Holo.width(font, line + " " + word, Holo.XS, 0.8F) > xw) {
                    Holo.draw(g, font, line.toString(), Holo.XS, x0 + xw / 2, ty, Holo.DIM, 0.8F, 0);
                    ty += Holo.height(Holo.XS) + 2 * u;
                    line.setLength(0);
                }
                line.append(line.isEmpty() ? "" : " ").append(word);
            }
            Holo.draw(g, font, line.toString(), Holo.XS, x0 + xw / 2, ty, Holo.DIM, 0.8F, 0);
        }

        // base stats: donor, base, fusion
        Holo.divider(g, x0, y(199), xw, Holo.GOLD);
        Holo.draw(g, font, tr("gui.nimm_chimera.station.stats"), Holo.SB, x0, y(203), Holo.GOLD, 1.6F, -1);
        float lx = x0 + xw;
        String[] legend = {tr("gui.nimm_chimera.station.fusion_short"), role(true), role(false)};
        int[] legendColor = {Holo.MINT, Holo.BLUE, Holo.VIOLET};
        for (int i = 0; i < 3; i++) {
            float ly = y(211.5F);
            float w = Holo.draw(g, font, legend[i], Holo.XS, lx, ly, Holo.SOFT, 0.6F, 1);
            float my = ly + Holo.height(Holo.XS) / 2;
            Holo.fill(g, new float[] {lx - w - 6 * u, my - 1 * u, lx - w - 2 * u, my - 1 * u,
                    lx - w - 2 * u, my + 1 * u, lx - w - 6 * u, my + 1 * u}, legendColor[i]);
            lx -= w + 10 * u;
        }
        String[] names = {"HP", "ATK", "DEF", "SPA", "SPD", "SPE"};
        int[] hs = baseStats(head);
        int[] bs = baseStats(body);
        FusionPreview fusionPreview = modePreview();
        List<Integer> fs = fusionPreview != null ? fusionPreview.baseStats() : List.of();
        float sy = y(220);
        float label = Math.max(17 * u, Holo.width(font, "ATK", Holo.XS, 0.6F) + 3 * u);
        float barX = x0 + label;
        float barW = xw - label - 18 * u;
        for (int i = 0; i < 6; i++) {
            float rowH = 7 * v;
            Holo.draw(g, font, names[i], Holo.XS, x0, sy + (rowH - Holo.height(Holo.XS)) / 2, Holo.SOFT, 0.6F, -1);
            Holo.fill(g, new float[] {barX, sy, barX + barW, sy, barX + barW, sy + rowH, barX, sy + rowH},
                    0x8C141A36);
            float[][] bars = {{hs[i], 0.6F * v, 1.4F * v}, {bs[i], 2.4F * v, 1.4F * v}};
            int[] colors = {Holo.VIOLET, Holo.BLUE};
            for (int k = 0; k < 2; k++) {
                if (bars[k][0] > 0) {
                    float len = barW * Math.min(1F, bars[k][0] / 200F);
                    float top = sy + bars[k][1];
                    Holo.fill(g, new float[] {barX, top, barX + len, top, barX + len, top + bars[k][2], barX,
                            top + bars[k][2]}, Holo.alpha(colors[k], 0.75F));
                }
            }
            String number = "?";
            if (i < fs.size() && !hidden) {
                int value = fs.get(i);
                float len = barW * Math.min(1F, value / 200F);
                float top = sy + 4.3F * v;
                Holo.fill(g, new float[] {barX, top, barX + len, top, barX + len, top + 2.2F * v, barX,
                        top + 2.2F * v}, Holo.MINT);
                Holo.line(g, barX, top + 1.1F * v, barX + len, top + 1.1F * v, 0, Holo.MINT, 1.5F);
                number = String.valueOf(value);
            } else if (fs.isEmpty()) {
                number = "";
            }
            Holo.draw(g, font, number, Holo.SB, x0 + xw, sy + (rowH - Holo.height(Holo.SB)) / 2, Holo.TEXT, 0.3F, 1);
            if (inside(mouseX, mouseY, x0, sy, xw, rowH) && head != null && body != null) {
                hoverInfo = Component.translatable("gui.nimm_chimera.station.stat.tip", names[i], hs[i], bs[i],
                        number.isEmpty() ? "?" : number);
            }
            sy += 7.8F * v;
        }
        Holo.divider(g, x0, y(267), xw, Holo.GOLD);
    }

    /**
     * The hover help: one Jade-style box in the free middle of the stage, under the top bar and above the fusion, between
     * the two pads. It is never larger than that room, so it can't cover a word or a model: a long text gets smaller.
     */
    private void renderInfo(GuiGraphics g, Component info, float size, int frame) {
        if (info == null || info.getString().isBlank()) {
            return;
        }
        float by = y(43);
        float roomW = bodyCx - headCx - podBox - 6 * u - 14 * u;
        float roomH = y(91) - by - 5 * u;
        Component text = Holo.text(info.getString(), Holo.S);
        float ts = Holo.textScale * size;
        float lineH = 9.5F * ts;
        List<FormattedCharSequence> lines = font.split(text, (int) (roomW / ts));
        while (lines.size() * lineH > roomH && ts > 0.3F * Holo.textScale) {
            ts *= 0.92F;
            lineH = 9.5F * ts;
            lines = font.split(text, (int) (roomW / ts));
        }
        float w = 0;
        for (FormattedCharSequence line : lines) {
            w = Math.max(w, font.width(line) * ts);
        }
        float bw = w + 14 * u;
        float bh = lines.size() * lineH + 5 * u;
        float bx = centerX - bw / 2;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        float[] shape = Holo.cut(bx, by, bw, bh, 3 * u, 1 | 4);
        Holo.fill(g, shape, 0xE60A0E20);
        Holo.stroke(g, shape, true, Holo.px() * 1.5F, Holo.alpha(frame, 0.8F), 1.5F);
        Holo.line(g, bx + 0.8F, by + 2 * u, bx + 0.8F, by + bh - 2 * u, 1.2F, frame, 1.5F);
        float ly = by + 2.5F * u;
        for (FormattedCharSequence line : lines) {
            g.pose().pushPose();
            g.pose().translate(bx + 7 * u, ly, 0);
            g.pose().scale(ts, ts, 1);
            g.drawString(font, line, 0, 0, Holo.TEXT, false);
            g.pose().popPose();
            ly += lineH;
        }
        g.pose().popPose();
    }

    // ---- Mouse: each viewer turns and zooms on its own ----

    private ModelViewport viewportAt(double x, double y) {
        if (inside(x, y, headCx - podBox / 2, podY - podBox / 2 + 2 * u - podBox / 2, podBox, podBox)) {
            return headViewport;
        }
        if (inside(x, y, bodyCx - podBox / 2, podY - podBox / 2 + 2 * u - podBox / 2, podBox, podBox)) {
            return bodyViewport;
        }
        if (inside(x, y, centerX - fusionBox / 2, circleY + 4 * u - fusionBox, fusionBox, fusionBox)) {
            return fusionViewport;
        }
        return null;
    }

    private static boolean inside(double x, double y, float boxX, float boxY, float w, float h) {
        return x >= boxX && x < boxX + w && y >= boxY && y < boxY + h;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        dragging = viewportAt(mouseX, mouseY);
        if (dragging != null) {
            dragging.press(button);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging != null) {
            dragging.release();
            dragging = null;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return dragging != null && dragging.drag(dragX, dragY)
                || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        ModelViewport viewport = viewportAt(mouseX, mouseY);
        if (viewport != null) {
            viewport.scroll(mouseX, mouseY, scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void removed() {
        if (!answered && !showingAnimation) {
            ClientNet.send(StationActionPayload.close());
        }
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
