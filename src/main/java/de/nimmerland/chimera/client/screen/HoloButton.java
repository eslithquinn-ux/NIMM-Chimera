/*
 * NIMM Chimera - button of the Chimera screens. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * The shared Nimmerland button: flat, top left and bottom right corner cut, one line around it, bright when the mouse is
 * on it. PRIMARY is gold (the main action, with an optional second line such as the price), DANGER rose; PICK is the
 * party's small Donor/Base (or Head/Body) buttons in their accent colour; FIELD shows a small label over its value
 * (typing, nature, ability); CLOSE is the X.
 *
 * Hover help isn't a Minecraft tooltip (it would cover the models): the screen shows {@link #info()} in one small
 * Jade-style box at the top.
 */
class HoloButton extends Button {

    enum Style { PRIMARY, GHOST, DANGER, PICK, FIELD, CLOSE }

    /** Top left and bottom right, the other two than a panel has. */
    private static final int CUTS = 1 | 4;
    private static final float EDGE_W = 1F;

    private final Style style;
    private int accent = Holo.FRAME;
    private boolean selected;
    private String label;
    private String sub;
    private int subColor = Holo.INK;
    private String tag;
    private int tagColor;
    private Component info;

    /**
     * The X in the top-right corner that every Chimera screen has (Es, 2026-12-25: always closable with Escape and
     * with an X).
     */
    static HoloButton close(net.minecraft.client.gui.screens.Screen screen) {
        return new HoloButton(screen.width - 15, 3, 11, 11, Component.translatable("gui.nimm_chimera.close"),
                Style.CLOSE, button -> screen.onClose());
    }

    HoloButton(float x, float y, float w, float h, Component message, Style style, OnPress onPress) {
        super(Math.round(x), Math.round(y), Math.max(1, Math.round(w)), Math.max(1, Math.round(h)), message, onPress,
                DEFAULT_NARRATION);
        this.style = style;
    }

    /** For the plain buttons of the other screens: Button.builder(...).build(HoloButton::new). */
    HoloButton(Builder builder) {
        super(builder);
        this.style = Style.GHOST;
    }

    HoloButton accent(int color) {
        accent = color;
        return this;
    }

    HoloButton selected(boolean value) {
        selected = value;
        return this;
    }

    HoloButton enabled(boolean value) {
        active = value;
        return this;
    }

    /** FIELD: the small label over the value. */
    HoloButton label(String value) {
        label = value;
        return this;
    }

    /** PRIMARY: a second, smaller line (the price). */
    HoloButton sub(String value, int color) {
        sub = value;
        subColor = color;
        return this;
    }

    /** FIELD: a short word at the right end (where the value comes from: DONOR, BASE...). */
    HoloButton tag(String value, int color) {
        tag = value;
        tagColor = color;
        return this;
    }

    HoloButton info(Component value) {
        info = value;
        return this;
    }

    Component info() {
        return info;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Font font = Minecraft.getInstance().font;
        boolean hot = active && isHoveredOrFocused();
        float x = getX();
        float y = getY();
        float w = getWidth();
        float h = getHeight();
        float c = Math.min(5, h / 3);
        String text = getMessage().getString();
        switch (style) {
            case CLOSE -> {
                float[] shape = Holo.cut(x, y, w, h, c, CUTS);
                Holo.fill(g, shape, hot ? 0xFF7A3A5C : 0xFF3A2450);
                Holo.stroke(g, shape, true, EDGE_W, hot ? Holo.HOVER_EDGE : Holo.ROSE, 0);
                float cx = x + w / 2;
                float cy = y + h / 2;
                float k = Math.min(w, h) * 0.2F;
                int cross = hot ? Holo.HOVER_EDGE : Holo.ROSE;
                Holo.line(g, cx - k, cy - k, cx + k, cy + k, 1F, cross, 0);
                Holo.line(g, cx + k, cy - k, cx - k, cy + k, 1F, cross, 0);
            }
            case PRIMARY -> {
                float[] shape = Holo.cut(x, y, w, h, c, CUTS);
                Holo.fill(g, shape, !active ? Holo.BAR : hot ? 0xFFFFF0C0 : Holo.GOLD);
                Holo.stroke(g, shape, true, EDGE_W, !active ? Holo.OFF_EDGE : hot ? 0xFFFFFFFF : 0xFFFFF6DA, 0);
                int ink = active ? Holo.INK : Holo.DIM;
                float th = Holo.height(Holo.TITLE);
                if (sub != null) {
                    // a letter is 7 of the line's 8 pixels high: count only what is seen, with a clear gap between the two
                    float seen = th * 7 / 8;
                    float gap = 2.5F * Holo.textScale;
                    float top = y + (h - seen - gap - Holo.height(Holo.XS) * 7 / 8) / 2;
                    Holo.draw(g, font, text, Holo.TITLE, x + w / 2, top, ink, 2F, 0);
                    Holo.drawIn(g, font, sub, Holo.XS, x + w / 2, top + seen + gap, active ? subColor : Holo.DIM, 0.8F, 0,
                            w - 8);
                } else {
                    Holo.draw(g, font, text, Holo.TITLE, x + w / 2, y + (h - th) / 2, ink, 2F, 0);
                }
            }
            case FIELD -> {
                float[] shape = Holo.cut(x, y, w, h, Math.min(3, c), CUTS);
                Holo.fill(g, shape, hot ? Holo.ROW_HOVER : Holo.WELL);
                Holo.stroke(g, shape, true, EDGE_W, hot ? Holo.HOVER_EDGE : active ? Holo.EDGE : Holo.OFF_EDGE, 0);
                float lx = x + 5;
                float lh = Holo.height(Holo.XS);
                float vh = Holo.height(Holo.SB);
                float gap = 1.5F * Holo.textScale;
                float top = y + (h - (lh + vh) * 7 / 8 - gap) / 2;
                Holo.draw(g, font, label != null ? label : "", Holo.XS, lx, top, Holo.DIM, 0.4F, -1);
                float right = x + w - 4;
                if (tag != null && active) {
                    // where the value comes from, on the label line so the value keeps the whole width
                    Holo.draw(g, font, tag, Holo.XS, right, top, tagColor, 0.2F, 1);
                } else if (active) {
                    Holo.draw(g, font, "›", Holo.M, right, y + (h - Holo.height(Holo.M)) / 2, Holo.GOLD, 0, 1);
                }
                float room = right - lx - (tag == null ? 8 * Holo.textScale : 0);
                Holo.drawIn(g, font, text, Holo.SB, lx, top + lh * 7 / 8 + gap, active ? Holo.TEXT : Holo.DIM, 0.8F, -1,
                        room);
            }
            case PICK -> {
                float[] shape = Holo.cut(x, y, w, h, Math.min(2, h / 4), CUTS);
                Holo.fill(g, shape, selected ? accent : hot ? Holo.lerp(Holo.BAR, accent, 0.35F) : Holo.BAR);
                Holo.stroke(g, shape, true, EDGE_W, hot ? Holo.HOVER_EDGE : active ? accent : Holo.OFF_EDGE, 0);
                Holo.drawIn(g, font, text, Holo.XS, x + w / 2, y + (h - Holo.height(Holo.XS)) / 2 + 0.3F,
                        selected ? Holo.INK : active ? accent : Holo.DIM, 0.7F, 0, w - 4);
            }
            default -> {
                boolean danger = style == Style.DANGER;
                float[] shape = Holo.cut(x, y, w, h, Math.min(3, c), CUTS);
                Holo.fill(g, shape, !active ? Holo.BAR : danger ? hot ? 0xFF7A3A5C : 0xFF3A2450
                        : hot || selected ? Holo.HOVER : Holo.ROW);
                Holo.stroke(g, shape, true, EDGE_W, !active ? Holo.OFF_EDGE : hot || selected ? Holo.HOVER_EDGE
                        : danger ? Holo.ROSE : Holo.BUTTON_EDGE, 0);
                int color = !active ? Holo.DIM : danger && !hot ? Holo.ROSE : Holo.TEXT;
                // long words get less spacing, then smaller letters, and what is still too long shrinks to fit
                float spacing = Holo.width(font, text, Holo.SB, 1.2F) <= w - 8 ? 1.2F : 0F;
                Holo.drawIn(g, font, text, Holo.SB, x + w / 2, y + (h - Holo.height(Holo.SB)) / 2 + 0.3F, color,
                        spacing, 0, w - 6);
            }
        }
    }
}
