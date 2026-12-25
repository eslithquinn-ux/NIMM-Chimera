/*
 * NIMM Chimera - flat rounded button (NIMM Mail family). Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** Flat rounded button in the Nimmerland palette; "selected" draws it like a lit segment (mode switch, H/B). */
class ChimeraButton extends Button {

    enum Style { PRIMARY, BLUE, MINT, GHOST, DANGER }

    private final Style style;
    private boolean selected;

    ChimeraButton(int x, int y, int w, int h, Component label, Style style, OnPress onPress) {
        super(x, y, w, h, label, onPress, DEFAULT_NARRATION);
        this.style = style;
    }

    ChimeraButton selected(boolean value) {
        selected = value;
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
            case PRIMARY -> ChimeraUi.LAVENDER;
            case BLUE -> ChimeraUi.BLUE;
            case MINT -> ChimeraUi.MINT;
            case GHOST -> ChimeraUi.TEXT_SOFT;
            case DANGER -> ChimeraUi.ROSE;
        };
        int textColor;
        boolean filled = style != Style.GHOST && style != Style.DANGER || selected;
        if (!active && !selected) {
            ChimeraUi.round(g, x, y, w, h, 0x14FFFFFF);
            ChimeraUi.outline(g, x, y, w, h, 0x22FFFFFF);
            textColor = ChimeraUi.TEXT_DIM;
        } else if (!filled) {
            ChimeraUi.round(g, x, y, w, h, hot ? ChimeraUi.alpha(accent, 0.22F) : 0x18FFFFFF);
            ChimeraUi.outline(g, x, y, w, h, ChimeraUi.alpha(accent, hot ? 0.9F : 0.45F));
            textColor = style == Style.DANGER ? ChimeraUi.ROSE : ChimeraUi.TEXT;
        } else {
            int base = selected && style == Style.GHOST ? ChimeraUi.LAVENDER : accent;
            int fill = hot ? ChimeraUi.lerp(base, 0xFFFFFFFF, 0.25F) : base;
            ChimeraUi.round(g, x, y, w, h, fill);
            g.fill(x + 2, y + 1, x + w - 2, y + 2, 0x55FFFFFF);
            textColor = 0xFF161233;
        }
        String s = font.plainSubstrByWidth(getMessage().getString(), w - 6);
        g.drawString(font, s, x + (w - font.width(s)) / 2, y + (h - 8) / 2 + 1, textColor, false);
    }
}
