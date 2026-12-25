/*
 * NIMM Chimera - Chimera Lab screen. Licensed under the MIT license (see LICENSE).
 * Look: the NIMM Mail family (ChimeraUi); all code and drawing here are Chimera's own (no assets).
 */
package de.nimmerland.chimera.client.screen;

import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.api.types.ElementalTypes;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import de.nimmerland.chimera.client.ClientNet;
import de.nimmerland.chimera.genetics.FusionMode;
import de.nimmerland.chimera.network.FusionPartView;
import de.nimmerland.chimera.network.FusionPreview;
import de.nimmerland.chimera.network.OpenStationPayload;
import de.nimmerland.chimera.network.StationActionPayload;
import de.nimmerland.chimera.network.StationEntry;
import de.nimmerland.chimera.network.StationMon;
import de.nimmerland.chimera.network.StationPreviewPayload;
import de.nimmerland.chimera.network.StationPreviewRequestPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Chimera Lab screen (also opened by the Fusion Injector): a fixed, centred night-sky window in the NIMM Mail look,
 * laid out mirror-symmetrically around its centre line.
 *
 *  - left column: the party (H = head, B = body, Open = a fusion to separate or re-fuse)
 *  - centre: head -> fusion <- body in 3D, joined by a turning DNA helix; names, typings, base stats, the price
 *  - right column: mode (Head/Body or Chimera), typing, nature, ability, the Chimera genome
 *  - footer: the buttons, centred
 *
 * Client only shows and asks; the server checks every button again (and takes the Poke dollars). Previews are asked
 * once per selection and cached, so the screen sends nothing while you just look at it.
 */
public final class FusionStationScreen extends Screen {

    /**
     * Window size (centred; 440 x 252, smaller on small screens or big GUI scales, e.g. 720p at scale 3) and the
     * mirror-symmetric columns.
     */
    private int W = 440;
    private int H = 252;
    private static final int HEADER = 24;
    private static final int PAD = 8;
    private int SIDE = 104;
    private static final int GAP = 6;
    private static final int ROW = 24;
    private int SMALL = 48;
    private int BIG = 80;
    private static final int BUTTON = 16;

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
    private boolean natureFromBody;
    private boolean abilityFromBody;

    private final Map<String, StationPreviewPayload> previews = new HashMap<>();
    private final Map<Integer, String> requested = new HashMap<>();
    private int nextRequest;

    private final ModelViewport headViewport = new ModelViewport().withoutFrame();
    private final ModelViewport fusionViewport = new ModelViewport().withoutFrame();
    private final ModelViewport bodyViewport = new ModelViewport().withoutFrame();
    private final FloatingState headState = new FloatingState();
    private final FloatingState fusionState = new FloatingState();
    private final FloatingState bodyState = new FloatingState();
    private ModelViewport dragging;

    // Layout (set in init): window origin, columns, viewers
    private int left;
    private int top;
    private int bodyTop;
    private int leftX;
    private int midX;
    private int midW;
    private int rightX;
    private int centerX;
    private int headX;
    private int fusionX;
    private int bodyX;
    private int fusionY;
    private int sideY;

    private boolean answered;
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
        String key = requested.remove(payload.requestId());
        if (key != null) {
            previews.put(key, payload);
            // Drop a picked type the new pair can't have
            if (primaryType != null && !payload.allowedTypes().contains(primaryType)) {
                primaryType = null;
                secondaryType = null;
            }
            if (secondaryType != null && !payload.allowedTypes().contains(secondaryType)) {
                secondaryType = null;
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
        if (key == null || previews.containsKey(key) || requested.containsValue(key)) {
            return;
        }
        int id = nextRequest++;
        requested.put(id, key);
        UUID none = new UUID(0, 0);
        ClientNet.send(fusionId != null
                ? new StationPreviewRequestPayload(id, fusionId, none, true, refuseSwapped)
                : new StationPreviewRequestPayload(id, headId, bodyId, false, false));
    }

    private void selectionChanged() {
        separateArmed = false;
        natureFromBody = false;
        abilityFromBody = false;
        headViewport.reset();
        bodyViewport.reset();
        fusionViewport.reset();
        requestPreview();
        rebuildWidgets();
    }

    private void pickHead(UUID id) {
        fusionId = null;
        if (id.equals(bodyId)) {
            bodyId = headId;
        }
        headId = id;
        selectionChanged();
    }

    private void pickBody(UUID id) {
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
        selectionChanged();
        // Nature and ability stay with the Pokémon they came from
        natureFromBody = !nature;
        abilityFromBody = !ability;
        rebuildWidgets();
    }

    // ---- Layout and widgets ----

    @Override
    protected void init() {
        W = Math.min(440, width - 8) & ~1;
        H = Math.min(252, height - 8) & ~1;
        SIDE = W >= 430 ? 104 : 92;
        BIG = H >= 248 ? 80 : 64;
        SMALL = H >= 248 ? 48 : 40;
        left = (width - W) / 2;
        top = (height - H) / 2;
        bodyTop = top + HEADER + 6;
        leftX = left + PAD;
        rightX = left + W - PAD - SIDE;
        midX = leftX + SIDE + GAP;
        midW = rightX - GAP - midX;
        centerX = left + W / 2;
        // Head and body viewers mirror each other around the centre line
        fusionX = centerX - BIG / 2;
        fusionY = bodyTop + 12;
        int sideGap = (midW - BIG) / 2 - SMALL - 4;
        headX = fusionX - sideGap - SMALL;
        bodyX = fusionX + BIG + sideGap;
        sideY = fusionY + BIG - SMALL;

        initParty();
        initOptions();
        initActions();
    }

    private int small() {
        return SMALL;
    }

    private void initParty() {
        int y = bodyTop + 12;
        int right = leftX + SIDE - 3;
        for (StationEntry entry : entries) {
            int rowY = y + (ROW - 12) / 2;
            if (entry.fusion()) {
                addRenderableWidget(new ChimeraButton(right - 30, rowY, 30, 12,
                        Component.translatable("gui.nimm_chimera.station.open_fusion"), ChimeraButton.Style.GHOST,
                        button -> pickFusion(entry))
                        .selected(entry.id().equals(fusionId))
                        .tip(Component.translatable("gui.nimm_chimera.station.open_fusion.tip")));
            } else {
                addRenderableWidget(new ChimeraButton(right - 30, rowY, 14, 12, Component.literal("H"),
                        ChimeraButton.Style.GHOST, button -> pickHead(entry.id()))
                        .selected(fusionId == null && entry.id().equals(headId))
                        .tip(Component.translatable("gui.nimm_chimera.station.as_head")));
                addRenderableWidget(new ChimeraButton(right - 14, rowY, 14, 12, Component.literal("B"),
                        ChimeraButton.Style.GHOST, button -> pickBody(entry.id()))
                        .selected(fusionId == null && entry.id().equals(bodyId))
                        .tip(Component.translatable("gui.nimm_chimera.station.as_body")));
            }
            y += ROW;
        }
    }

    private void initOptions() {
        int x = rightX + 4;
        int w = SIDE - 8;
        int y = bodyTop + 12;
        boolean ready = headMon() != null && bodyMon() != null;

        // Mode: a two-segment switch
        addRenderableWidget(new ChimeraButton(x, y, w, 14,
                Component.translatable("gui.nimm_chimera.station.mode.head_body.short_label"), ChimeraButton.Style.GHOST,
                button -> {
                    mode = FusionMode.HEAD_BODY;
                    rebuildWidgets();
                })
                .selected(mode == FusionMode.HEAD_BODY)
                .tip(Component.translatable("gui.nimm_chimera.station.mode.head_body.tip")));
        addRenderableWidget(new ChimeraButton(x, y + 16, w, 14,
                Component.translatable("gui.nimm_chimera.station.mode.chimera.short_label"), ChimeraButton.Style.GHOST,
                button -> {
                    mode = FusionMode.CHIMERA;
                    rebuildWidgets();
                })
                .selected(mode == FusionMode.CHIMERA)
                .tip(Component.translatable("gui.nimm_chimera.station.mode.chimera.tip")));
        y += 30 + 18;

        // Typing: cycle through the types of both parts ("Auto" = the usual head + body rule)
        StationPreviewPayload preview = preview();
        List<String> allowed = preview != null ? preview.allowedTypes() : List.of();
        addRenderableWidget(new ChimeraButton(x, y, w, 14, typeLabel("gui.nimm_chimera.station.type1", primaryType,
                "gui.nimm_chimera.station.type.auto"), ChimeraButton.Style.GHOST, button -> {
                    primaryType = cycle(allowed, primaryType, null, true);
                    if (primaryType == null || primaryType.equals(secondaryType)) {
                        secondaryType = null;
                    }
                    rebuildWidgets();
                })
                .enabled(ready && !allowed.isEmpty())
                .tip(Component.translatable("gui.nimm_chimera.station.type.tip")));
        y += 16;
        addRenderableWidget(new ChimeraButton(x, y, w, 14, typeLabel("gui.nimm_chimera.station.type2", secondaryType,
                "gui.nimm_chimera.station.type.none"), ChimeraButton.Style.GHOST, button -> {
                    secondaryType = cycle(allowed, secondaryType, primaryType, true);
                    rebuildWidgets();
                })
                .enabled(ready && primaryType != null && allowed.size() > 1));
        y += 14 + 18;

        // Nature and ability: from the head or from the body
        StationMon head = headMon();
        StationMon body = bodyMon();
        StationMon natureSource = natureFromBody ? body : head;
        StationMon abilitySource = abilityFromBody ? body : head;
        addRenderableWidget(new ChimeraButton(x, y, w, 14, sourceLabel(natureSource != null ? natureSource.nature()
                : null, natureFromBody), ChimeraButton.Style.GHOST, button -> {
                    natureFromBody = !natureFromBody;
                    rebuildWidgets();
                })
                .enabled(ready)
                .tip(natureSource != null ? Component.translatable("gui.fusionmon.confirm.nature").append(": ")
                        .append(natureSource.natureEffect()) : null));
        y += 16;
        addRenderableWidget(new ChimeraButton(x, y, w, 14, sourceLabel(abilitySource != null ? abilitySource.ability()
                : null, abilityFromBody), ChimeraButton.Style.GHOST, button -> {
                    abilityFromBody = !abilityFromBody;
                    rebuildWidgets();
                })
                .enabled(ready)
                .tip(abilitySource != null ? abilitySource.abilityDescription() : null));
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
        return mode == FusionMode.CHIMERA ? preview.priceChimera() : preview.priceHeadBody();
    }

    private boolean canPay(long price) {
        return free || price >= 0 && balance >= price;
    }

    private void initActions() {
        int y = top + H - 22 - BUTTON;
        StationEntry fusion = selectedFusion();
        boolean ready = headMon() != null && bodyMon() != null && preview() != null;
        long price = price();

        // The footer row is centred: [swap] [fuse] [close] or [swap] [re-fuse] [separate] [back] [close]
        List<ChimeraButton> row = new ArrayList<>();
        row.add(new ChimeraButton(0, y, 64, BUTTON, Component.translatable("gui.fusionmon.confirm.swap"),
                ChimeraButton.Style.GHOST, button -> swap())
                .enabled(headMon() != null && bodyMon() != null)
                .tip(Component.translatable("gui.nimm_chimera.station.swap.tip")));
        if (fusion == null) {
            row.add(new ChimeraButton(0, y, 96, BUTTON, Component.translatable("gui.nimm_chimera.station.fuse_now"),
                    ChimeraButton.Style.PRIMARY, button -> {
                        FusionAnimationScreen.await(new FusionAnimationScreen(view(headMon()), view(bodyMon()),
                                fusionView()));
                        send(StationActionPayload.Action.FUSE, headId, bodyId, false);
                        answered = true;
                        onClose();
                    })
                    .enabled(ready && canPay(price))
                    .tip(Component.translatable(canPay(price) ? "gui.nimm_chimera.station.fuse.tip"
                            : "gui.nimm_chimera.station.too_expensive")));
        } else {
            row.add(new ChimeraButton(0, y, 80, BUTTON, Component.translatable("gui.nimm_chimera.station.refuse"),
                    ChimeraButton.Style.PRIMARY, button -> {
                        FusionAnimationScreen.await(new FusionAnimationScreen(view(headMon()), view(bodyMon()),
                                fusionView()));
                        send(StationActionPayload.Action.REFUSE, fusionId, fusionId, refuseSwapped);
                        answered = true;
                        onClose();
                    })
                    .enabled(ready && canPay(price))
                    .tip(Component.translatable(canPay(price) ? "gui.nimm_chimera.station.refuse.tip"
                            : "gui.nimm_chimera.station.too_expensive")));
            long separatePrice = free ? 0 : fusion.separatePrice();
            row.add(new ChimeraButton(0, y, 80, BUTTON, Component.translatable(separateArmed
                    ? "gui.nimm_chimera.station.separate.sure" : "gui.nimm_chimera.station.separate"),
                    ChimeraButton.Style.DANGER, button -> {
                        if (!separateArmed) {
                            separateArmed = true;
                            rebuildWidgets();
                            return;
                        }
                        separateArmed = false;
                        send(StationActionPayload.Action.SEPARATE, fusionId, fusionId, false);
                        fusionId = null;
                        rebuildWidgets();
                    })
                    .enabled(bodyRoom && canPay(separatePrice))
                    .tip(bodyRoom ? Component.translatable("gui.nimm_chimera.station.separate.cost",
                            priceText(separatePrice)) : Component.translatable("gui.nimm_chimera.station.no_room")));
            row.add(new ChimeraButton(0, y, 80, BUTTON, Component.translatable("gui.nimm_chimera.station.back"),
                    ChimeraButton.Style.GHOST, button -> {
                        fusionId = null;
                        selectionChanged();
                    }));
        }
        row.add(new ChimeraButton(0, y, 64, BUTTON, Component.translatable("gui.fusionmon.confirm.cancel"),
                ChimeraButton.Style.GHOST, button -> onClose()));
        int total = -GAP;
        for (ChimeraButton button : row) {
            total += button.getWidth() + GAP;
        }
        int x = centerX - total / 2;
        for (ChimeraButton button : row) {
            button.setX(x);
            x += button.getWidth() + GAP;
            addRenderableWidget(button);
        }
    }

    private Component priceText(long price) {
        if (free || price == 0) {
            return Component.translatable("gui.nimm_chimera.station.free");
        }
        return Component.literal(String.format(java.util.Locale.ROOT, "%,d", price));
    }

    private void send(StationActionPayload.Action action, UUID head, UUID body, boolean swapped) {
        ClientNet.send(new StationActionPayload(action, head, body, swapped, mode.ordinal(),
                primaryType != null ? primaryType : "", secondaryType != null ? secondaryType : "",
                natureFromBody, abilityFromBody));
    }

    // ---- Labels ----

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

    private static Component typeLabel(String key, String type, String emptyKey) {
        return Component.translatable(key, type != null ? typeName(type) : Component.translatable(emptyKey));
    }

    private static Component sourceLabel(Component value, boolean fromBody) {
        if (value == null) {
            return Component.literal("-");
        }
        return Component.literal(fromBody ? "B: " : "H: ").append(value);
    }

    private static FusionPartView view(StationMon mon) {
        return mon != null ? mon.view() : null;
    }

    /** The fusion as the chosen mode and typing will make it. */
    private FusionPartView fusionView() {
        StationPreviewPayload payload = preview();
        if (payload == null) {
            return null;
        }
        FusionPreview preview = mode == FusionMode.CHIMERA ? payload.chimeraPreview() : payload.preview();
        List<Component> types = preview.types();
        if (primaryType != null) {
            types = new ArrayList<>();
            types.add(typeName(primaryType));
            if (secondaryType != null) {
                types.add(typeName(secondaryType));
            }
        }
        return new FusionPartView(preview.name(), preview.level(), types, preview.model());
    }

    // ---- Drawing ----

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        ChimeraUi.panel(graphics, left, top, W, H);
        // Header: item icon, title, balance (mirrors the icon on the right)
        graphics.renderItem(new net.minecraft.world.item.ItemStack(lab
                ? de.nimmerland.chimera.item.ModItems.CHIMERA_LAB.get()
                : de.nimmerland.chimera.item.ModItems.FUSION_INJECTOR.get()), left + 5, top + 3);
        graphics.drawString(font, title, left + 24, top + 7, ChimeraUi.TEXT, false);
        String money = free ? Component.translatable("gui.nimm_chimera.station.free_mode").getString()
                : balance == Long.MAX_VALUE ? "" : String.format(java.util.Locale.ROOT, "%,d", balance);
        if (!money.isEmpty()) {
            int mx = left + W - 10 - font.width(money);
            graphics.drawString(font, money, mx, top + 7, free ? ChimeraUi.MINT : ChimeraUi.GOLD, false);
            if (!free) {
                ChimeraUi.coin(graphics, mx - 8, top + 11);
            }
        }
        ChimeraUi.wishLine(graphics, left + 6, top + 20, W - 12, 0x90);

        // Three cards: the side ones are the same size, mirrored around the centre
        int cardH = top + H - 30 - BUTTON - bodyTop;
        ChimeraUi.card(graphics, leftX, bodyTop, SIDE, cardH);
        ChimeraUi.card(graphics, rightX, bodyTop, SIDE, cardH);
        ChimeraUi.card(graphics, midX, bodyTop, midW, cardH);
        ChimeraUi.motto(graphics, font, centerX, top + H - 12);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        // Party
        ChimeraUi.label(graphics, font, Component.translatable("gui.nimm_chimera.station.party"), leftX + SIDE / 2,
                bodyTop + 3, ChimeraUi.LAVENDER);
        int y = bodyTop + 12;
        for (StationEntry entry : entries) {
            renderRow(graphics, entry, leftX + 3, y, mouseX, mouseY);
            y += ROW;
        }
        if (entries.isEmpty()) {
            ChimeraUi.label(graphics, font, Component.literal("-"), leftX + SIDE / 2, y + 4, ChimeraUi.TEXT_DIM);
        }

        // Options
        int ox = rightX + SIDE / 2;
        int oy = bodyTop + 3;
        ChimeraUi.label(graphics, font, Component.translatable("gui.nimm_chimera.station.mode"), ox, oy,
                ChimeraUi.LAVENDER);
        oy += 9 + 30 + 9;
        ChimeraUi.label(graphics, font, Component.translatable("gui.nimm_chimera.station.typing"), ox, oy,
                ChimeraUi.LAVENDER);
        oy += 9 + 30 + 9;
        ChimeraUi.label(graphics, font, Component.translatable("gui.nimm_chimera.station.traits"), ox, oy,
                ChimeraUi.LAVENDER);
        oy += 9 + 30 + 8;
        StationPreviewPayload preview = preview();
        if (mode == FusionMode.CHIMERA && preview != null && oy + 12 <= top + H - 32 - BUTTON) {
            ChimeraUi.pill(graphics, font, ox, oy, Component.translatable("gui.nimm_chimera.station.genome",
                    Component.translatable("gui.nimm_chimera.rarity." + preview.rarity())).getString(),
                    rarityColor(preview.rarity()));
            oy += 16;
        }
        List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.translatable(
                mode == FusionMode.CHIMERA ? "gui.nimm_chimera.station.mode.chimera.short"
                        : "gui.nimm_chimera.station.mode.head_body.short"), SIDE - 10);
        for (net.minecraft.util.FormattedCharSequence line : lines) {
            if (oy > top + H - 34 - BUTTON) {
                break;
            }
            graphics.drawString(font, line, ox - font.width(line) / 2, oy, ChimeraUi.TEXT_DIM, false);
            oy += 9;
        }

        renderStage(graphics, partialTick);
    }

    private static int rarityColor(String rarity) {
        return switch (rarity) {
            case "uncommon" -> ChimeraUi.MINT;
            case "rare" -> ChimeraUi.BLUE;
            case "epic" -> ChimeraUi.LAVENDER;
            case "legendary" -> ChimeraUi.GOLD;
            default -> ChimeraUi.TEXT_SOFT;
        };
    }

    private void renderRow(GuiGraphics graphics, StationEntry entry, int x, int y, int mouseX, int mouseY) {
        boolean selected = entry.id().equals(fusionId)
                || fusionId == null && (entry.id().equals(headId) || entry.id().equals(bodyId));
        int w = SIDE - 6;
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + ROW - 2;
        ChimeraUi.round(graphics, x, y, w, ROW - 2, selected ? ChimeraUi.CARD_SELECTED
                : hover ? ChimeraUi.CARD_HOVER : ChimeraUi.CARD);
        FusionPartView view = entry.mon().view();
        int nameWidth = w - (entry.fusion() ? 36 : 36);
        graphics.drawString(font, FusionScreenLayout.fit(font, view.name(), nameWidth), x + 4, y + 3,
                entry.fusion() ? ChimeraUi.LAVENDER : ChimeraUi.TEXT, false);
        int barX = x + 4;
        for (String id : entry.mon().typeIds()) {
            ElementalType type = ElementalTypes.get(id);
            int color = type != null ? 0xFF000000 | type.getHue() : 0xFF777777;
            ChimeraUi.round(graphics, barX, y + 14, 8, 4, color);
            barX += 10;
        }
        // Level up to the buttons (they take the right 30 px): "Lv. 100", or just "100" if that doesn't fit
        String level = Component.translatable("gui.fusionmon.level", view.level()).getString();
        if (barX + 2 + font.width(level) > x + w - 33) {
            level = String.valueOf(view.level());
        }
        graphics.drawString(font, level, barX + 2, y + 12, ChimeraUi.TEXT_DIM, false);
    }

    private void renderStage(GuiGraphics graphics, float partialTick) {
        StationMon head = headMon();
        StationMon body = bodyMon();
        FusionPartView fusion = fusionView();
        StationPreviewPayload preview = preview();
        boolean hidden = preview != null && !preview.preview().discovered();
        int small = small();

        ChimeraUi.label(graphics, font, Component.translatable("gui.fusionmon.part.head"), headX + small / 2,
                sideY - 11, ChimeraUi.BLUE);
        ChimeraUi.label(graphics, font, Component.translatable("gui.nimm_chimera.station.result"), centerX,
                bodyTop + 3, ChimeraUi.LAVENDER);
        ChimeraUi.label(graphics, font, Component.translatable("gui.fusionmon.part.body"), bodyX + small / 2,
                sideY - 11, ChimeraUi.MINT);

        // The helix joins head -> fusion <- body, behind the boxes
        int helixY = sideY + small / 2;
        ChimeraUi.helix(graphics, headX + small, fusionX, helixY, 4, head != null ? 1F : 0.35F);
        ChimeraUi.helix(graphics, fusionX + BIG, bodyX, helixY, 4, body != null ? 1F : 0.35F);

        viewer(graphics, headViewport, head != null ? head.view() : null, headState, headX, sideY, small,
                partialTick, false, ChimeraUi.BLUE, "gui.nimm_chimera.station.pick_head");
        viewer(graphics, fusionViewport, fusion, fusionState, fusionX, fusionY, BIG, partialTick, hidden,
                ChimeraUi.LAVENDER, head != null && body != null ? "gui.nimm_chimera.station.loading"
                        : "gui.nimm_chimera.station.pick");
        viewer(graphics, bodyViewport, body != null ? body.view() : null, bodyState, bodyX, sideY, small,
                partialTick, false, ChimeraUi.MINT, "gui.nimm_chimera.station.pick_body");

        int labelY = fusionY + BIG + 4;
        label(graphics, head != null ? head.view() : null, headX + small / 2, labelY, small + 20, false);
        label(graphics, fusion, centerX, labelY, BIG + 20, hidden);
        label(graphics, body != null ? body.view() : null, bodyX + small / 2, labelY, small + 20, false);

        int statsY = fusionY + BIG + 28;
        if (preview != null) {
            renderStats(graphics, preview.preview().baseStats(), statsY, hidden);
        }

        // Price, centred above the buttons
        long price = price();
        int priceY = top + H - 30 - BUTTON - 16;
        if (selectedFusion() != null || head != null && body != null) {
            if (price < 0) {
                ChimeraUi.pill(graphics, font, centerX, priceY, "...", ChimeraUi.TEXT_DIM);
            } else {
                String text = Component.translatable(selectedFusion() != null ? "gui.nimm_chimera.station.price_refuse"
                        : "gui.nimm_chimera.station.price", priceText(price)).getString();
                int w = ChimeraUi.pill(graphics, font, centerX + 5, priceY, text,
                        canPay(price) ? (free ? ChimeraUi.MINT : ChimeraUi.GOLD) : ChimeraUi.ROSE);
                if (!free && price > 0) {
                    ChimeraUi.coin(graphics, centerX + 5 - w / 2 - 7, priceY + 6);
                }
            }
        }
    }

    /**
     * Base stats in two mirrored columns of three (HP/Atk/Def | SpA/SpD/Spe): name and number on the outside, bars
     * growing from the centre line outwards, so both halves are exact mirror images.
     */
    private void renderStats(GuiGraphics graphics, List<Integer> stats, int y, boolean hidden) {
        String[] names = {"HP", "Atk", "Def", "SpA", "SpD", "Spe"};
        int text = 40;
        int barMax = midW / 2 - 8 - text;
        for (int i = 0; i < Math.min(6, stats.size()); i++) {
            int rowY = y + (i % 3) * 9;
            int value = hidden ? 0 : stats.get(i);
            int length = Math.max(1, Math.min(barMax, value * barMax / 180));
            int color = statColor(value);
            String number = hidden ? "?" : String.valueOf(value);
            if (i < 3) {
                int barRight = centerX - 3;
                int barLeft = barRight - barMax;
                ChimeraUi.round(graphics, barLeft, rowY + 2, barMax, 4, 0x22FFFFFF);
                ChimeraUi.round(graphics, barRight - length, rowY + 2, length, 4, color);
                graphics.drawString(font, number, barLeft - 3 - font.width(number), rowY, ChimeraUi.TEXT, false);
                graphics.drawString(font, names[i], barLeft - text, rowY, ChimeraUi.TEXT_DIM, false);
            } else {
                int barLeft = centerX + 3;
                int barRight = barLeft + barMax;
                ChimeraUi.round(graphics, barLeft, rowY + 2, barMax, 4, 0x22FFFFFF);
                ChimeraUi.round(graphics, barLeft, rowY + 2, length, 4, color);
                graphics.drawString(font, number, barRight + 3, rowY, ChimeraUi.TEXT, false);
                graphics.drawString(font, names[i], barRight + text - font.width(names[i]), rowY,
                        ChimeraUi.TEXT_DIM, false);
            }
        }
    }

    private static int statColor(int value) {
        if (value >= 120) {
            return ChimeraUi.MINT;
        }
        if (value >= 90) {
            return ChimeraUi.BLUE;
        }
        if (value >= 60) {
            return ChimeraUi.LAVENDER;
        }
        return ChimeraUi.ROSE;
    }

    private void viewer(GuiGraphics graphics, ModelViewport viewport, FusionPartView view, FloatingState state, int x,
                        int y, int size, float partialTick, boolean silhouette, int accent, String emptyKey) {
        ChimeraUi.round(graphics, x, y, size, size, 0x99090A1E);
        ChimeraUi.outline(graphics, x, y, size, size, ChimeraUi.alpha(accent, view != null ? 0.8F : 0.3F));
        if (view == null) {
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.translatable(emptyKey),
                    size - 6);
            int ly = y + size / 2 - lines.size() * 9 / 2;
            for (net.minecraft.util.FormattedCharSequence line : lines) {
                graphics.drawString(font, line, x + size / 2 - font.width(line) / 2, ly, ChimeraUi.TEXT_DIM, false);
                ly += 9;
            }
            return;
        }
        viewport.render(graphics, view.model(), state, "", x + 1, y + 1, size - 2, partialTick, null, null,
                silhouette);
    }

    private void label(GuiGraphics graphics, FusionPartView view, int x, int y, int maxWidth, boolean hidden) {
        if (view == null) {
            return;
        }
        Component name = hidden ? Component.translatable("gui.fusionmon.confirm.unknown")
                : view.name().copy().append(Component.literal(" ").append(Component.translatable(
                "gui.fusionmon.level", view.level())).withColor(ChimeraUi.TEXT_DIM));
        Component fitted = FusionScreenLayout.fit(font, name, maxWidth);
        graphics.drawString(font, fitted, x - font.width(fitted) / 2, y, ChimeraUi.TEXT, false);
        if (!hidden) {
            Component types = FusionScreenLayout.fit(font, FusionScreenLayout.joinTypes(view.types()), maxWidth);
            graphics.drawString(font, types, x - font.width(types) / 2, y + 10, ChimeraUi.TEXT_SOFT, false);
        }
    }

    // ---- Mouse: each viewer turns and zooms on its own ----

    private ModelViewport viewportAt(double x, double y) {
        if (inside(x, y, headX, sideY, small())) {
            return headViewport;
        }
        if (inside(x, y, fusionX, fusionY, BIG)) {
            return fusionViewport;
        }
        if (inside(x, y, bodyX, sideY, small())) {
            return bodyViewport;
        }
        return null;
    }

    private static boolean inside(double x, double y, int boxX, int boxY, int size) {
        return x >= boxX && x < boxX + size && y >= boxY && y < boxY + size;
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
            viewport.scroll(scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void removed() {
        if (!answered) {
            ClientNet.send(StationActionPayload.close());
        }
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
