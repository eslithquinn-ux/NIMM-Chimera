/*
 * NIMM Chimera - Chimera Lab screen. Licensed under the MIT license (see LICENSE).
 * Look: dark alchemy on the Nimmerland night sky (ChimeraUi); all code, drawing and textures are Chimera's own.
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
 * The Chimera Lab screen (also opened by the Fusion Injector): a centred "dark alchemy" window (gold filigree on a
 * night sky), laid out mirror-symmetrically around its centre line.
 *
 *  - left column: the party (H = head, B = body diamonds, Edit = a fusion to separate or re-fuse)
 *  - centre: a turning transmutation circle with the fusion big in the middle and head / body in round frames on
 *    its edge; the price on a banner, then name, typing and base stats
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
    private int SMALL = 32;
    private int BIG = 72;
    /** Radius of the transmutation circle around the fusion. */
    private int RING = 54;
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

    private final ModelViewport headViewport = new ModelViewport().withoutFrame().withFit(1.25F);
    private final ModelViewport fusionViewport = new ModelViewport().withoutFrame().withFit(1.25F);
    private final ModelViewport bodyViewport = new ModelViewport().withoutFrame().withFit(1.25F);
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
    private int circleY;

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
        showingAnimation = false;
        W = Math.min(440, width - 8) & ~1;
        H = Math.min(252, height - 8) & ~1;
        SIDE = W >= 430 ? 104 : 92;
        boolean roomy = H >= 248;
        BIG = roomy ? 72 : 60;
        SMALL = roomy ? 32 : 28;
        RING = BIG / 2 + 2 + (roomy ? 16 : 12);
        left = (width - W) / 2;
        top = (height - H) / 2;
        bodyTop = top + HEADER + 6;
        leftX = left + PAD;
        rightX = left + W - PAD - SIDE;
        midX = leftX + SIDE + GAP;
        midW = rightX - GAP - midX;
        centerX = left + W / 2;
        // The fusion sits big in the middle of the circle; head and body mirror each other on its edge
        circleY = bodyTop + 10 + RING;
        fusionX = centerX - BIG / 2;
        fusionY = circleY - BIG / 2;
        int sideOffset = Math.min(RING + 6, midW / 2 - SMALL / 2 - 6);
        headX = centerX - sideOffset - SMALL / 2;
        bodyX = centerX + sideOffset - SMALL / 2;
        sideY = circleY - SMALL / 2;

        initParty();
        initOptions();
        initActions();
    }

    private int small() {
        return SMALL;
    }

    private void initParty() {
        int y = bodyTop + 20;
        int right = leftX + SIDE - 5;
        for (StationEntry entry : entries) {
            int rowY = y + (ROW - 2 - 13) / 2;
            if (entry.fusion()) {
                addRenderableWidget(new ChimeraButton(right - 28, rowY, 28, 13,
                        Component.translatable("gui.nimm_chimera.station.open_fusion"), ChimeraButton.Style.GHOST,
                        button -> pickFusion(entry))
                        .selected(entry.id().equals(fusionId))
                        .tip(Component.translatable("gui.nimm_chimera.station.open_fusion.tip")));
            } else {
                addRenderableWidget(new ChimeraButton(right - 29, rowY, 13, 13, Component.literal("H"),
                        ChimeraButton.Style.GHOST, button -> pickHead(entry.id()))
                        .diamond()
                        .selected(fusionId == null && entry.id().equals(headId))
                        .tip(Component.translatable("gui.nimm_chimera.station.as_head")));
                addRenderableWidget(new ChimeraButton(right - 13, rowY, 13, 13, Component.literal("B"),
                        ChimeraButton.Style.BLUE, button -> pickBody(entry.id()))
                        .diamond()
                        .selected(fusionId == null && entry.id().equals(bodyId))
                        .tip(Component.translatable("gui.nimm_chimera.station.as_body")));
            }
            y += ROW;
        }
    }

    private void initOptions() {
        int x = rightX + 6;
        int w = SIDE - 12;
        int y = bodyTop + 30;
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
        y += 30 + 12;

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
        y += 14 + 12;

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
        int y = top + H - 24 - BUTTON;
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
        ChimeraUi.crest(graphics, font, left, top, W, title);
        // Under the crest: the motto of the machine on the left, the balance on the right (mirrored)
        Component hint = Component.translatable("gui.nimm_chimera.station.subtitle");
        graphics.drawString(font, FusionScreenLayout.fit(font, hint, W / 2 - 70), left + 14, top + 16,
                ChimeraUi.TEXT_DIM, false);
        String money = free ? Component.translatable("gui.nimm_chimera.station.free_mode").getString()
                : balance == Long.MAX_VALUE ? "" : String.format(java.util.Locale.ROOT, "%,d", balance);
        if (!money.isEmpty()) {
            int mx = left + W - 14 - font.width(money);
            graphics.drawString(font, money, mx, top + 16, free ? ChimeraUi.MINT : ChimeraUi.GOLD_HI, true);
            if (!free) {
                ChimeraUi.coin(graphics, mx - 7, top + 19);
            }
        }

        // Three cards: the side ones are the same size, mirrored around the centre
        int cardH = top + H - 32 - BUTTON - bodyTop;
        ChimeraUi.card(graphics, font, leftX, bodyTop, SIDE, cardH,
                Component.translatable("gui.nimm_chimera.station.party"));
        ChimeraUi.card(graphics, font, rightX, bodyTop, SIDE, cardH,
                Component.translatable("gui.nimm_chimera.station.essence"));
        ChimeraUi.card(graphics, font, midX, bodyTop, midW, cardH, null);
        ChimeraUi.motto(graphics, font, centerX, top + H - 11);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        // Party
        int y = bodyTop + 20;
        for (StationEntry entry : entries) {
            renderRow(graphics, entry, leftX + 3, y, mouseX, mouseY);
            y += ROW;
        }
        if (entries.isEmpty()) {
            ChimeraUi.label(graphics, font, Component.literal("-"), leftX + SIDE / 2, y + 4, ChimeraUi.TEXT_DIM);
        }

        // Options: small headers between the button groups
        int ox = rightX + SIDE / 2;
        int oy = bodyTop + 21;
        graphics.drawString(font, Component.translatable("gui.nimm_chimera.station.mode"), ox
                - font.width(Component.translatable("gui.nimm_chimera.station.mode")) / 2, oy, ChimeraUi.TEXT_DIM, false);
        oy += 9 + 30 + 3;
        graphics.drawString(font, Component.translatable("gui.nimm_chimera.station.typing"), ox
                - font.width(Component.translatable("gui.nimm_chimera.station.typing")) / 2, oy, ChimeraUi.TEXT_DIM, false);
        oy += 9 + 30 + 3;
        graphics.drawString(font, Component.translatable("gui.nimm_chimera.station.traits"), ox
                - font.width(Component.translatable("gui.nimm_chimera.station.traits")) / 2, oy, ChimeraUi.TEXT_DIM, false);
        oy += 9 + 30 + 4;
        StationPreviewPayload preview = preview();
        if (mode == FusionMode.CHIMERA && preview != null && oy + 16 <= top + H - 34 - BUTTON) {
            Component genome = Component.translatable("gui.nimm_chimera.station.genome",
                    Component.translatable("gui.nimm_chimera.rarity." + preview.rarity()));
            graphics.drawString(font, genome, ox - font.width(genome) / 2, oy, rarityColor(preview.rarity()), false);
            // rarity as five diamonds: Common 1 .. Legendary 5
            int stars = switch (preview.rarity()) {
                case "uncommon" -> 2;
                case "rare" -> 3;
                case "epic" -> 4;
                case "legendary" -> 5;
                default -> 1;
            };
            for (int i = 0; i < 5; i++) {
                int sx = ox - 16 + i * 8;
                if (i < stars) {
                    ChimeraUi.diamond(graphics, sx, oy + 14, 3, ChimeraUi.GOLD);
                } else {
                    ChimeraUi.diamondOutline(graphics, sx, oy + 14, 3, ChimeraUi.GOLD_LO);
                }
            }
            oy += 22;
        }
        List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.translatable(
                mode == FusionMode.CHIMERA ? "gui.nimm_chimera.station.mode.chimera.short"
                        : "gui.nimm_chimera.station.mode.head_body.short"), SIDE - 10);
        for (net.minecraft.util.FormattedCharSequence line : lines) {
            if (oy > top + H - 42 - BUTTON) {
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
        boolean asHead = fusionId == null && entry.id().equals(headId);
        boolean asBody = fusionId == null && entry.id().equals(bodyId);
        boolean selected = entry.id().equals(fusionId) || asHead || asBody;
        x += 2;
        int w = SIDE - 10;
        int h = ROW - 2;
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int accent = asBody ? ChimeraUi.BLUE : ChimeraUi.LAVENDER;
        ChimeraUi.plate(graphics, x, y, w, h, 4, selected ? ChimeraUi.alpha(accent, 0.26F)
                : hover ? ChimeraUi.CARD_HOVER : ChimeraUi.CARD);
        ChimeraUi.plateOutline(graphics, x, y, w, h, 4, selected ? accent : ChimeraUi.alpha(ChimeraUi.GOLD_LO, 0.75F));
        FusionPartView view = entry.mon().view();
        int nameWidth = w - 36;
        graphics.drawString(font, FusionScreenLayout.fit(font, view.name(), nameWidth), x + 4, y + 3,
                entry.fusion() ? ChimeraUi.LAVENDER : ChimeraUi.TEXT, false);
        int dotX = x + 6;
        for (String id : entry.mon().typeIds()) {
            ElementalType type = ElementalTypes.get(id);
            int color = type != null ? 0xFF000000 | type.getHue() : 0xFF777777;
            ChimeraUi.diamond(graphics, dotX, y + 16, 2, color);
            dotX += 7;
        }
        // Level up to the buttons (they take the right 30 px): "Lv. 100", or just "100" if that doesn't fit
        String level = Component.translatable("gui.fusionmon.level", view.level()).getString();
        int levelX = dotX;
        if (levelX + font.width(level) > x + w - 33) {
            level = String.valueOf(view.level());
        }
        graphics.drawString(font, level, levelX, y + 12, ChimeraUi.TEXT_DIM, false);
    }

    private void renderStage(GuiGraphics graphics, float partialTick) {
        StationMon head = headMon();
        StationMon body = bodyMon();
        FusionPartView fusion = fusionView();
        StationPreviewPayload preview = preview();
        boolean hidden = preview != null && !preview.preview().discovered();
        int small = small();
        boolean ready = head != null && body != null;

        // The transmutation circle turns slowly (faster once both souls are in), behind everything
        float spin = (System.currentTimeMillis() % 120000L) / 1000F * (ready ? 9F : 3F);
        ChimeraUi.glow(graphics, centerX, circleY, RING + 10, ready ? 0x30B79BFA : 0x18B79BFA);
        ChimeraUi.transmutation(graphics, centerX, circleY, RING, spin, ready ? 0.95F : 0.55F);

        int r = BIG / 2 + 2;
        int rs = small / 2 + 2;
        ChimeraUi.soul(graphics, centerX, circleY, r, ChimeraUi.MINT, fusion != null);
        ChimeraUi.soul(graphics, headX + small / 2, circleY, rs, ChimeraUi.LAVENDER, head != null);
        ChimeraUi.soul(graphics, bodyX + small / 2, circleY, rs, ChimeraUi.BLUE, body != null);

        viewer(graphics, headViewport, head != null ? head.view() : null, headState, headX, sideY, small,
                partialTick, false, "gui.nimm_chimera.station.pick_head_short");
        viewer(graphics, fusionViewport, fusion, fusionState, fusionX, fusionY, BIG, partialTick, hidden,
                ready ? "gui.nimm_chimera.station.loading" : "gui.nimm_chimera.station.pick");
        viewer(graphics, bodyViewport, body != null ? body.view() : null, bodyState, bodyX, sideY, small,
                partialTick, false, "gui.nimm_chimera.station.pick_body_short");

        // HEAD / BODY under the side frames, with the names under them
        int sideLabelY = circleY + rs + 4;
        ChimeraUi.label(graphics, font, Component.translatable("gui.fusionmon.part.head"), headX + small / 2,
                sideLabelY, ChimeraUi.LAVENDER);
        ChimeraUi.label(graphics, font, Component.translatable("gui.fusionmon.part.body"), bodyX + small / 2,
                sideLabelY, ChimeraUi.BLUE);
        int sideNameWidth = Math.max(30, (centerX - 46) - (midX + 4));
        if (head != null) {
            Component n = FusionScreenLayout.fit(font, head.view().name(), sideNameWidth);
            graphics.drawString(font, n, headX + small / 2 - font.width(n) / 2, sideLabelY + 10, ChimeraUi.TEXT_SOFT,
                    false);
        }
        if (body != null) {
            Component n = FusionScreenLayout.fit(font, body.view().name(), sideNameWidth);
            graphics.drawString(font, n, bodyX + small / 2 - font.width(n) / 2, sideLabelY + 10, ChimeraUi.TEXT_SOFT,
                    false);
        }

        // Price on a banner over the bottom of the circle
        long price = price();
        int priceY = circleY + RING - 7;
        if (selectedFusion() != null || ready) {
            if (price < 0) {
                ChimeraUi.pill(graphics, font, centerX, priceY, "...", ChimeraUi.TEXT_DIM);
            } else {
                String text = Component.translatable(selectedFusion() != null ? "gui.nimm_chimera.station.price_refuse"
                        : "gui.nimm_chimera.station.price", priceText(price)).getString();
                int color = canPay(price) ? (free ? ChimeraUi.MINT : ChimeraUi.GOLD_HI) : ChimeraUi.ROSE;
                int w = ChimeraUi.pill(graphics, font, centerX + 5, priceY, text, color);
                if (!free && price > 0) {
                    ChimeraUi.coin(graphics, centerX + 5 - w / 2 - 7, priceY + 6);
                }
            }
        }

        int labelY = circleY + RING + 9;
        label(graphics, fusion, centerX, labelY, midW - 16, hidden);
        if (preview != null) {
            renderStats(graphics, preview.preview().baseStats(), labelY + 21, hidden);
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
            int rowY = y + (i % 3) * 8;
            int value = hidden ? 0 : stats.get(i);
            int length = Math.max(1, Math.min(barMax, value * barMax / 180));
            int color = statColor(value);
            String number = hidden ? "?" : String.valueOf(value);
            if (i < 3) {
                int barRight = centerX - 3;
                int barLeft = barRight - barMax;
                graphics.fill(barLeft, rowY + 3, barRight, rowY + 4, 0x30FFFFFF);
                graphics.fill(barRight - length, rowY + 2, barRight, rowY + 5, color);
                ChimeraUi.diamond(graphics, barRight - length, rowY + 3, 2, ChimeraUi.GOLD_HI);
                graphics.drawString(font, number, barLeft - 3 - font.width(number), rowY, ChimeraUi.TEXT, false);
                graphics.drawString(font, names[i], barLeft - text, rowY, ChimeraUi.TEXT_DIM, false);
            } else {
                int barLeft = centerX + 3;
                int barRight = barLeft + barMax;
                graphics.fill(barLeft, rowY + 3, barRight, rowY + 4, 0x30FFFFFF);
                graphics.fill(barLeft, rowY + 2, barLeft + length, rowY + 5, color);
                ChimeraUi.diamond(graphics, barLeft + length, rowY + 3, 2, ChimeraUi.GOLD_HI);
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
            return ChimeraUi.GOLD;
        }
        if (value >= 60) {
            return ChimeraUi.GOLD_LO;
        }
        return ChimeraUi.ROSE;
    }

    private void viewer(GuiGraphics graphics, ModelViewport viewport, FusionPartView view, FloatingState state, int x,
                        int y, int size, float partialTick, boolean silhouette, String emptyKey) {
        if (view == null) {
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.translatable(emptyKey),
                    size - 4);
            int ly = y + size / 2 - lines.size() * 9 / 2 + 1;
            for (net.minecraft.util.FormattedCharSequence line : lines) {
                graphics.drawString(font, line, x + size / 2 - font.width(line) / 2, ly, ChimeraUi.TEXT_DIM, false);
                ly += 9;
            }
            return;
        }
        viewport.render(graphics, view.model(), state, "", x, y, size, partialTick, null, null, silhouette);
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
