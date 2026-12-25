/*
 * NIMM Chimera - gold-filigree button for the alchemy Lab screen. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/**
 * A plate with cut corners and a thin gold edge. PRIMARY is solid gold (the main action), DANGER rose; "selected"
 * lights it in its accent (lavender, or blue for BLUE) with small diamonds at both ends. diamond() turns a square
 * button into a rhombus (the H / B picks in the party list).
 */
class ChimeraButton extends Button {

    enum Style { PRIMARY, BLUE, MINT, GHOST, DANGER }

    private final Style style;
    private boolean selected;
    private boolean diamond;

    ChimeraButton(int x, int y, int w, int h, Component label, Style style, OnPress onPress) {
        super(x, y, w, h, label, onPress, DEFAULT_NARRATION);
        this.style = style;
    }

    ChimeraButton selected(boolean value) {
        selected = value;
        return this;
    }

    ChimeraButton diamond() {
        diamond = true;
        return this;
    }

    ChimeraButton tip(Component text) {
        if (text != null) {
            setTooltip(Tooltip.create(text));
        }
        return this;
    }

    ChimeraButton enabled(boolean value) {
        active = value;
        return this;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Font font = Minecraft.getInstance().font;
        boolean hot = active && isHoveredOrFocused();
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        int accent = switch (style) {
            case BLUE -> ChimeraUi.BLUE;
            case MINT -> ChimeraUi.MINT;
            case DANGER -> ChimeraUi.ROSE;
            default -> ChimeraUi.LAVENDER;
        };
        String s = font.plainSubstrByWidth(getMessage().getString(), w - 6);
        int tx = x + (w - font.width(s)) / 2;
        int ty = y + (h - 8) / 2 + 1;

        if (diamond) {
            int cx = x + w / 2;
            int cy = y + h / 2;
            int r = Math.min(w, h) / 2;
            if (selected) {
                ChimeraUi.diamond(g, cx, cy, r, accent);
                g.drawString(font, s, cx - font.width(s) / 2 + 1, cy - 3, ChimeraUi.INK, false);
            } else {
                ChimeraUi.diamond(g, cx, cy, r, hot ? 0xFF2A2140 : 0xFF141026);
                ChimeraUi.diamondOutline(g, cx, cy, r, active ? (hot ? ChimeraUi.GOLD_HI : ChimeraUi.GOLD_LO)
                        : 0x40FFFFFF);
                g.drawString(font, s, cx - font.width(s) / 2 + 1, cy - 3, active ? ChimeraUi.GOLD
                        : ChimeraUi.TEXT_DIM, false);
            }
            return;
        }

        int c = Math.min(4, h / 3);
        if (!active && !selected) {
            ChimeraUi.plate(g, x, y, w, h, c, 0x14FFFFFF);
            ChimeraUi.plateOutline(g, x, y, w, h, c, 0x30FFFFFF);
            g.drawString(font, s, tx, ty, ChimeraUi.TEXT_DIM, false);
        } else if (style == Style.PRIMARY) {
            // solid gold: a gradient from bright to deep gold, dark text, ink diamonds at both ends
            int top = hot ? 0xFFFFF0C0 : ChimeraUi.GOLD_HI;
            int bottom = hot ? ChimeraUi.GOLD : ChimeraUi.GOLD_LO;
            ChimeraUi.plate(g, x, y, w, c, c, top);
            g.fillGradient(x, y + c, x + w, y + h - c, top, bottom);
            for (int i = 0; i < c; i++) {
                g.fill(x + i + 1, y + h - c + i, x + w - i - 1, y + h - c + i + 1, bottom);
            }
            ChimeraUi.plateOutline(g, x, y, w, h, c, ChimeraUi.GOLD_DK);
            if (w > font.width(s) + 24) {
                ChimeraUi.diamond(g, x + 7, y + h / 2, 2, ChimeraUi.INK);
                ChimeraUi.diamond(g, x + w - 8, y + h / 2, 2, ChimeraUi.INK);
            }
            g.drawString(font, s, tx, ty, ChimeraUi.INK, false);
        } else if (selected) {
            ChimeraUi.plate(g, x, y, w, h, c, ChimeraUi.alpha(accent, hot ? 0.55F : 0.42F));
            ChimeraUi.plateOutline(g, x, y, w, h, c, accent);
            if (w > font.width(s) + 20) {
                ChimeraUi.diamond(g, x + 6, y + h / 2, 2, accent);
                ChimeraUi.diamond(g, x + w - 7, y + h / 2, 2, accent);
            }
            g.drawString(font, s, tx, ty, ChimeraUi.TEXT, true);
        } else {
            int edge = style == Style.DANGER ? ChimeraUi.ROSE : hot ? ChimeraUi.GOLD_HI : ChimeraUi.GOLD_LO;
            ChimeraUi.plate(g, x, y, w, h, c, hot ? 0xF0261E3C : 0xE6141026);
            ChimeraUi.plateOutline(g, x, y, w, h, c, edge);
            if (h >= 15) {
                ChimeraUi.plateOutline(g, x + 2, y + 2, w - 4, h - 4, Math.max(1, c - 1), ChimeraUi.alpha(edge, 0.3F));
            }
            g.drawString(font, s, tx, ty, style == Style.DANGER ? ChimeraUi.ROSE
                    : hot ? ChimeraUi.GOLD_HI : ChimeraUi.GOLD, false);
        }
    }
}
