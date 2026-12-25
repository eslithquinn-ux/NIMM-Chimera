/*
 * NIMM Chimera - Fusion Station screen. Licensed under the MIT license (see LICENSE).
 * Layout idea inspired by all-in-one fuser screens; all code and drawing here are Chimera's own (no assets).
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
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Fusion Station: everything the Fusion Injector does in one screen.
 * Left: the party (pick any Pokémon as HEAD or BODY, or pick a fusion to separate or re-fuse it).
 * Middle: head -> fusion <- body in 3D, with base stats. Right: mode (Head/Body or Chimera), typing, nature, ability.
 *
 * Client only shows and asks; the server checks every button again. Previews are asked once per selection and
 * cached, so the screen sends nothing while you just look at it.
 */
public final class FusionStationScreen extends Screen {

    private static final int PANEL = 0xC0101018;
    private static final int PANEL_EDGE = 0xFF3A2E5C;
    private static final int ACCENT = 0xB98CFF;
    private static final int ROW = 22;
    private static final int LEFT_WIDTH = 118;
    private static final int RIGHT_WIDTH = 128;
    private static final int M = FusionScreenLayout.MARGIN;

    private List<StationEntry> entries;
    private boolean bodyRoom;
    private int injectors;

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

    private final ModelViewport headViewport = new ModelViewport();
    private final ModelViewport fusionViewport = new ModelViewport();
    private final ModelViewport bodyViewport = new ModelViewport();
    private final FloatingState headState = new FloatingState();
    private final FloatingState fusionState = new FloatingState();
    private final FloatingState bodyState = new FloatingState();
    private ModelViewport dragging;

    // Layout (set in init)
    private int top;
    private int bottom;
    private int middleX;
    private int middleWidth;
    private int box;
    private int side;
    private int headX;
    private int fusionX;
    private int bodyX;
    private int boxY;
    private int sideY;
    private int statsY;
    private int rightX;

    private boolean answered;
    /** Separate needs a second click ("Sure?"), so a misclick never splits a fusion. */
    private boolean separateArmed;

    public FusionStationScreen(OpenStationPayload payload) {
        super(Component.translatable("gui.nimm_chimera.station.title"));
        accept(payload);
    }

    /** New party from the server (after separating, or the party changed). Keeps the selection that still exists. */
    public void accept(OpenStationPayload payload) {
        entries = payload.entries();
        bodyRoom = payload.bodyRoom();
        injectors = payload.injectors();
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
        top = M + 14;
        bottom = height - M - FusionScreenLayout.BUTTON - 2;
        middleX = M + LEFT_WIDTH + M;
        rightX = width - M - RIGHT_WIDTH;
        middleWidth = rightX - M - middleX;

        int free = bottom - top - FusionScreenLayout.STATS_HEIGHT - 2 * FusionScreenLayout.LINE - 18;
        int gap = 14;
        box = Math.max(40, Math.min(Math.min(free, 150), (int) ((middleWidth - 2 * gap) / 2.5F)));
        side = Math.round(box * 0.75F);
        int total = 2 * side + box + 2 * gap;
        headX = middleX + (middleWidth - total) / 2;
        fusionX = headX + side + gap;
        bodyX = fusionX + box + gap;
        boxY = top + FusionScreenLayout.LINE + 2;
        sideY = boxY + box - side;
        statsY = boxY + box + 2 * FusionScreenLayout.LINE + 6;

        initParty();
        initOptions();
        initActions();
    }

    private void initParty() {
        int y = top + FusionScreenLayout.LINE + 2;
        int x = M + 2;
        for (StationEntry entry : entries) {
            int rowY = y;
            if (entry.fusion()) {
                Button pick = Button.builder(Component.translatable("gui.nimm_chimera.station.open_fusion"),
                                button -> pickFusion(entry))
                        .bounds(x + LEFT_WIDTH - 40, rowY + 1, 36, ROW - 4)
                        .tooltip(Tooltip.create(Component.translatable("gui.nimm_chimera.station.open_fusion.tip")))
                        .build();
                pick.active = !entry.id().equals(fusionId);
                addRenderableWidget(pick);
            } else {
                Button head = Button.builder(Component.literal("H"), button -> pickHead(entry.id()))
                        .bounds(x + LEFT_WIDTH - 40, rowY + 1, 17, ROW - 4)
                        .tooltip(Tooltip.create(Component.translatable("gui.nimm_chimera.station.as_head")))
                        .build();
                head.active = fusionId != null || !entry.id().equals(headId);
                addRenderableWidget(head);
                Button body = Button.builder(Component.literal("B"), button -> pickBody(entry.id()))
                        .bounds(x + LEFT_WIDTH - 21, rowY + 1, 17, ROW - 4)
                        .tooltip(Tooltip.create(Component.translatable("gui.nimm_chimera.station.as_body")))
                        .build();
                body.active = fusionId != null || !entry.id().equals(bodyId);
                addRenderableWidget(body);
            }
            y += ROW;
        }
    }

    private void initOptions() {
        int x = rightX + 4;
        int w = RIGHT_WIDTH - 8;
        int y = top + FusionScreenLayout.LINE + 2;
        boolean ready = headMon() != null && bodyMon() != null;

        // Mode
        addRenderableWidget(Button.builder(Component.translatable(mode == FusionMode.CHIMERA
                                ? "gui.nimm_chimera.station.mode.chimera" : "gui.nimm_chimera.station.mode.head_body"),
                        button -> {
                            mode = mode == FusionMode.CHIMERA ? FusionMode.HEAD_BODY : FusionMode.CHIMERA;
                            rebuildWidgets();
                        })
                .bounds(x, y, w, FusionScreenLayout.BUTTON)
                .tooltip(Tooltip.create(Component.translatable(mode == FusionMode.CHIMERA
                        ? "gui.nimm_chimera.station.mode.chimera.tip" : "gui.nimm_chimera.station.mode.head_body.tip")))
                .build());
        y += FusionScreenLayout.BUTTON + 14;

        // Typing: cycle through the types of both parts ("Auto" = the usual head + body rule)
        StationPreviewPayload preview = preview();
        List<String> allowed = preview != null ? preview.allowedTypes() : List.of();
        Button first = addRenderableWidget(Button.builder(typeLabel("gui.nimm_chimera.station.type1", primaryType,
                        "gui.nimm_chimera.station.type.auto"), button -> {
                    primaryType = cycle(allowed, primaryType, null, true);
                    if (primaryType == null || primaryType.equals(secondaryType)) {
                        secondaryType = null;
                    }
                    rebuildWidgets();
                })
                .bounds(x, y, w, FusionScreenLayout.BUTTON)
                .tooltip(Tooltip.create(Component.translatable("gui.nimm_chimera.station.type.tip")))
                .build());
        first.active = ready && !allowed.isEmpty();
        y += FusionScreenLayout.BUTTON + 2;
        Button second = addRenderableWidget(Button.builder(typeLabel("gui.nimm_chimera.station.type2", secondaryType,
                        "gui.nimm_chimera.station.type.none"), button -> {
                    secondaryType = cycle(allowed, secondaryType, primaryType, true);
                    rebuildWidgets();
                })
                .bounds(x, y, w, FusionScreenLayout.BUTTON)
                .build());
        second.active = ready && primaryType != null && allowed.size() > 1;
        y += FusionScreenLayout.BUTTON + 14;

        // Nature and ability: from the head or from the body
        StationMon head = headMon();
        StationMon body = bodyMon();
        StationMon natureSource = natureFromBody ? body : head;
        StationMon abilitySource = abilityFromBody ? body : head;
        Button nature = addRenderableWidget(Button.builder(sourceLabel("gui.fusionmon.confirm.nature",
                        natureSource != null ? natureSource.nature() : null, natureFromBody), button -> {
                    natureFromBody = !natureFromBody;
                    rebuildWidgets();
                })
                .bounds(x, y, w, FusionScreenLayout.BUTTON)
                .tooltip(natureSource != null ? Tooltip.create(natureSource.natureEffect()) : null)
                .build());
        nature.active = ready;
        y += FusionScreenLayout.BUTTON + 2;
        Button ability = addRenderableWidget(Button.builder(sourceLabel("gui.fusionmon.confirm.ability",
                        abilitySource != null ? abilitySource.ability() : null, abilityFromBody), button -> {
                    abilityFromBody = !abilityFromBody;
                    rebuildWidgets();
                })
                .bounds(x, y, w, FusionScreenLayout.BUTTON)
                .tooltip(abilitySource != null ? Tooltip.create(abilitySource.abilityDescription()) : null)
                .build());
        ability.active = ready;
    }

    private void initActions() {
        int y = height - M - FusionScreenLayout.BUTTON;
        int w = 74;
        StationEntry fusion = selectedFusion();
        boolean ready = headMon() != null && bodyMon() != null && preview() != null;

        // Swap sits under the three viewers
        Button swap = addRenderableWidget(Button.builder(Component.translatable("gui.fusionmon.confirm.swap"),
                        button -> swap())
                .bounds(fusionX + box / 2 - 30, boxY + box + 2 * FusionScreenLayout.LINE - 8, 60, 14)
                .build());
        swap.active = headMon() != null && bodyMon() != null;

        int x = middleX + (middleWidth - (fusion != null ? 3 : 1) * (w + 4) - (w + 4)) / 2;
        if (fusion == null) {
            Button fuse = addRenderableWidget(Button.builder(
                            Component.translatable("gui.nimm_chimera.station.fuse", injectors), button -> {
                                FusionAnimationScreen.await(new FusionAnimationScreen(view(headMon()),
                                        view(bodyMon()), fusionView()));
                                send(StationActionPayload.Action.FUSE, headId, bodyId, false);
                                answered = true;
                                onClose();
                            })
                    .bounds(x, y, w, FusionScreenLayout.BUTTON)
                    .tooltip(Tooltip.create(Component.translatable("gui.nimm_chimera.station.fuse.tip")))
                    .build());
            fuse.active = ready && injectors > 0;
            x += w + 4;
        } else {
            Button refuse = addRenderableWidget(Button.builder(
                            Component.translatable("gui.nimm_chimera.station.refuse"), button -> {
                                FusionAnimationScreen.await(new FusionAnimationScreen(view(headMon()),
                                        view(bodyMon()), fusionView()));
                                send(StationActionPayload.Action.REFUSE, fusionId, fusionId, refuseSwapped);
                                answered = true;
                                onClose();
                            })
                    .bounds(x, y, w, FusionScreenLayout.BUTTON)
                    .tooltip(Tooltip.create(Component.translatable("gui.nimm_chimera.station.refuse.tip")))
                    .build());
            refuse.active = ready && injectors > 0;
            x += w + 4;
            Button separate = addRenderableWidget(Button.builder(
                            Component.translatable(separateArmed ? "gui.nimm_chimera.station.separate.sure"
                                    : "gui.nimm_chimera.station.separate"), button -> {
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
                    .bounds(x, y, w, FusionScreenLayout.BUTTON)
                    .tooltip(Tooltip.create(Component.translatable(bodyRoom
                            ? "gui.nimm_chimera.station.separate.tip" : "gui.nimm_chimera.station.no_room")))
                    .build());
            separate.active = bodyRoom && injectors > 0;
            x += w + 4;
            addRenderableWidget(Button.builder(Component.translatable("gui.nimm_chimera.station.back"), button -> {
                        fusionId = null;
                        selectionChanged();
                    })
                    .bounds(x, y, w, FusionScreenLayout.BUTTON)
                    .build());
            x += w + 4;
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.fusionmon.confirm.cancel"), button -> onClose())
                .bounds(x, y, w, FusionScreenLayout.BUTTON)
                .build());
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

    private static Component sourceLabel(String key, Component value, boolean fromBody) {
        MutableComponent label = Component.translatable(key).append(": ");
        if (value == null) {
            return label.append("-");
        }
        return label.append(value).append(Component.literal(fromBody ? " (B)" : " (H)").withColor(0xAAAAAA));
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
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, M + 2, ACCENT);

        // Party panel
        panel(graphics, M, top, LEFT_WIDTH, M + LEFT_WIDTH, bottom - 2);
        graphics.drawString(font, Component.translatable("gui.nimm_chimera.station.party"), M + 4, top + 2,
                FusionScreenLayout.YELLOW);
        int y = top + FusionScreenLayout.LINE + 2;
        for (StationEntry entry : entries) {
            renderRow(graphics, entry, M + 2, y);
            y += ROW;
        }

        // Options panel
        panel(graphics, rightX, top, RIGHT_WIDTH, rightX + RIGHT_WIDTH, bottom - 2);
        int x = rightX + 4;
        int lineY = top + 2;
        graphics.drawString(font, Component.translatable("gui.nimm_chimera.station.mode"), x, lineY,
                FusionScreenLayout.YELLOW);
        lineY += FusionScreenLayout.LINE + 2 + FusionScreenLayout.BUTTON + 3;
        graphics.drawString(font, Component.translatable("gui.nimm_chimera.station.typing"), x, lineY,
                FusionScreenLayout.YELLOW);
        lineY += 2 * FusionScreenLayout.BUTTON + 2 + 14;
        graphics.drawString(font, Component.translatable("gui.nimm_chimera.station.traits"), x, lineY,
                FusionScreenLayout.YELLOW);
        StationPreviewPayload preview = preview();
        int infoY = lineY + 11 + 2 * FusionScreenLayout.BUTTON + 6;
        if (mode == FusionMode.CHIMERA && preview != null) {
            graphics.drawString(font, Component.translatable("gui.nimm_chimera.station.genome",
                    Component.translatable("gui.nimm_chimera.rarity." + preview.rarity())), x, infoY, ACCENT);
            infoY += FusionScreenLayout.LINE;
        }
        graphics.drawWordWrap(font, Component.translatable(mode == FusionMode.CHIMERA
                        ? "gui.nimm_chimera.station.mode.chimera.short" : "gui.nimm_chimera.station.mode.head_body.short"),
                x, infoY, RIGHT_WIDTH - 8, FusionScreenLayout.GRAY);

        renderViewers(graphics, partialTick);
    }

    private void panel(GuiGraphics graphics, int x, int y, int w, int right, int bottomY) {
        graphics.fill(x, y, right, bottomY, PANEL);
        graphics.renderOutline(x, y, w, bottomY - y, PANEL_EDGE);
    }

    private void renderRow(GuiGraphics graphics, StationEntry entry, int x, int y) {
        boolean selected = entry.id().equals(fusionId) || entry.id().equals(headId) || entry.id().equals(bodyId);
        if (selected) {
            graphics.fill(x, y, x + LEFT_WIDTH - 4, y + ROW - 2, 0x40B98CFF);
        }
        FusionPartView view = entry.mon().view();
        int nameWidth = LEFT_WIDTH - 46;
        graphics.drawString(font, FusionScreenLayout.fit(font, view.name(), nameWidth), x + 2, y + 2,
                entry.fusion() ? ACCENT : FusionScreenLayout.WHITE);
        // Types as small coloured bars, level beside them
        int barX = x + 2;
        for (String id : entry.mon().typeIds()) {
            ElementalType type = ElementalTypes.get(id);
            int color = type != null ? 0xFF000000 | type.getHue() : 0xFF777777;
            graphics.fill(barX, y + 12, barX + 14, y + 16, color);
            barX += 16;
        }
        graphics.drawString(font, Component.translatable("gui.fusionmon.level", view.level()), barX + 2, y + 11,
                FusionScreenLayout.GRAY, false);
        String badge = entry.id().equals(headId) && fusionId == null ? "H"
                : entry.id().equals(bodyId) && fusionId == null ? "B" : null;
        if (badge != null) {
            graphics.drawString(font, badge, x + nameWidth + 2, y + 2, FusionScreenLayout.YELLOW);
        }
    }

    private void renderViewers(GuiGraphics graphics, float partialTick) {
        StationMon head = headMon();
        StationMon body = bodyMon();
        FusionPartView fusion = fusionView();
        StationPreviewPayload preview = preview();
        boolean hidden = preview != null && !preview.preview().discovered();

        graphics.drawCenteredString(font, Component.translatable("gui.fusionmon.part.head"), headX + side / 2,
                sideY - FusionScreenLayout.LINE, FusionScreenLayout.YELLOW);
        graphics.drawCenteredString(font, Component.translatable("gui.fusionmon.part.body"), bodyX + side / 2,
                sideY - FusionScreenLayout.LINE, FusionScreenLayout.YELLOW);
        viewer(graphics, headViewport, head != null ? head.view() : null, headState, headX, sideY, side,
                partialTick, false, "gui.nimm_chimera.station.pick_head");
        viewer(graphics, fusionViewport, fusion, fusionState, fusionX, boxY, box, partialTick, hidden,
                head != null && body != null ? "gui.nimm_chimera.station.loading" : "gui.nimm_chimera.station.pick");
        viewer(graphics, bodyViewport, body != null ? body.view() : null, bodyState, bodyX, sideY, side,
                partialTick, false, "gui.nimm_chimera.station.pick_body");
        int arrowY = sideY + side / 2 - font.lineHeight / 2;
        graphics.drawCenteredString(font, "→", (headX + side + fusionX) / 2, arrowY, FusionScreenLayout.GRAY);
        graphics.drawCenteredString(font, "←", (fusionX + box + bodyX) / 2, arrowY, FusionScreenLayout.GRAY);

        int labelY = boxY + box + 3;
        label(graphics, head != null ? head.view() : null, headX + side / 2, labelY, side + 10, false);
        label(graphics, fusion, fusionX + box / 2, labelY, box + 10, hidden);
        label(graphics, body != null ? body.view() : null, bodyX + side / 2, labelY, side + 10, false);

        if (preview != null) {
            FusionScreenLayout.renderStats(graphics, font, preview.preview().baseStats(),
                    middleX + middleWidth / 2, statsY, middleWidth, hidden);
        }
    }

    private void viewer(GuiGraphics graphics, ModelViewport viewport, FusionPartView view, FloatingState state, int x,
                        int y, int size, float partialTick, boolean silhouette, String emptyKey) {
        if (view == null) {
            graphics.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xFF555555);
            graphics.fill(x, y, x + size, y + size, 0xFF000000);
            graphics.drawWordWrap(font, Component.translatable(emptyKey), x + 4, y + size / 2 - 8, size - 8,
                    FusionScreenLayout.GRAY);
            return;
        }
        viewport.render(graphics, view.model(), state, "", x, y, size, partialTick, null, null, silhouette);
    }

    private void label(GuiGraphics graphics, FusionPartView view, int x, int y, int maxWidth, boolean hidden) {
        if (view == null) {
            return;
        }
        Component name = hidden ? Component.translatable("gui.fusionmon.confirm.unknown")
                : view.name().copy().append(Component.literal(" ")
                .append(Component.translatable("gui.fusionmon.level", view.level()))
                .withColor(FusionScreenLayout.GRAY));
        graphics.drawCenteredString(font, FusionScreenLayout.fit(font, name, maxWidth), x, y,
                FusionScreenLayout.WHITE);
        if (!hidden) {
            graphics.drawCenteredString(font, FusionScreenLayout.fit(font,
                    FusionScreenLayout.joinTypes(view.types()), maxWidth), x, y + FusionScreenLayout.LINE,
                    FusionScreenLayout.GRAY);
        }
    }

    // ---- Mouse: each viewer turns and zooms on its own ----

    private ModelViewport viewportAt(double x, double y) {
        if (inside(x, y, headX, sideY, side)) {
            return headViewport;
        }
        if (inside(x, y, fusionX, boxY, box)) {
            return fusionViewport;
        }
        if (inside(x, y, bodyX, sideY, side)) {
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
