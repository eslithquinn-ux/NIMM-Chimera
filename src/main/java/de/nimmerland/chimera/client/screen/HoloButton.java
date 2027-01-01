/*
 * NIMM Chimera - holographic button for the Chimera Lab screen. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * Glass plates with cut corners and a glowing edge (Holo), in the Chimera Lab's colours. PRIMARY is the
 * lavender-to-blue gradient of the Lab's two flasks with a gold edge (the main action, with an optional second line
 * such as the price), DANGER rose, GHOST gold; PICK is the party's small Donor/Base (or
 * Head/Body) buttons in their accent colour; FIELD shows a small label over its value (typing, nature, ability);
 * CLOSE is the hexagon with an X.
 *
 * Hover help isn't a Minecraft tooltip (it would cover the models): the screen shows {@link #info()} in one small
 * Jade-style box at the top.
 */
class HoloButton extends Button {

    enum Style { PRIMARY, GHOST, DANGER, PICK, FIELD, CLOSE }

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
                float cx = x + w / 2;
                float cy = y + h / 2;
                float r = Math.min(w, h) / 2;
                Holo.fill(g, Holo.hexagon(cx, cy, r, 30), hot ? Holo.alpha(Holo.MAGENTA, 0.3F) : Holo.GLASS);
                Holo.stroke(g, Holo.hexagon(cx, cy, r, 30), true, 0.6F, Holo.MAGENTA, hot ? 2.5F : 1.2F);
                float k = r * 0.38F;
                Holo.line(g, cx - k, cy - k, cx + k, cy + k, 1F, Holo.MAGENTA, 0);
                Holo.line(g, cx + k, cy - k, cx - k, cy + k, 1F, Holo.MAGENTA, 0);
            }
            case PRIMARY -> {
                // v0.7 alchemy: an engraved gold plate (light top, dark bottom) in a dark outer rim
                float[] shape = Holo.cut(x, y, w, h, c * 0.8F, 1 | 2 | 4 | 8);
                if (active) {
                    int top = hot ? 0xFFFFF0C0 : Holo.GOLD;
                    int bottom = hot ? Holo.FRAME : Holo.lerp(Holo.FRAME, Holo.GOLD_LO, 0.55F);
                    Holo.glow(g, x + w / 2, y + h / 2, w * 0.62F, h * 1.1F, hot ? 0x66FFD890 : 0x40E0B070);
                    Holo.fill(g, shape, top, bottom, y, y + h, false);
                    Holo.stroke(g, shape, true, Holo.px() * 1.5F, Holo.GOLD_LO, 0);
                    Holo.stroke(g, Holo.cut(x + 1.5F, y + 1.5F, w - 3, h - 3, c * 0.6F, 1 | 2 | 4 | 8), true,
                            Holo.px(), Holo.alpha(0xFFFFF6DA, 0.8F), 0);
                } else {
                    Holo.fill(g, shape, 0x6014183A);
                    Holo.stroke(g, shape, true, Holo.px() * 1.5F, Holo.alpha(Holo.DIM, 0.8F), 0);
                }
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
                float[] shape = Holo.cut(x, y, w, h, Math.min(2, c), 1 | 2 | 4 | 8);
                Holo.fill(g, shape, hot ? 0xB0221A3A : 0x9A100D22);
                Holo.stroke(g, shape, true, Holo.px() * 1.5F, Holo.alpha(Holo.FRAME, active ? (hot ? 0.9F : 0.45F)
                        : 0.2F), hot ? 1.2F : 0);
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
                float[] shape = Holo.cut(x, y, w, h, Math.min(2, h / 4), 1 | 2 | 4 | 8);
                if (selected) {
                    Holo.fill(g, shape, Holo.alpha(accent, hot ? 0.95F : 0.85F));
                    Holo.stroke(g, shape, true, Holo.px() * 1.5F, accent, 2F);
                } else {
                    Holo.fill(g, shape, hot ? Holo.alpha(accent, 0.22F) : 0xB00A0E22);
                    Holo.stroke(g, shape, true, Holo.px() * 1.5F, Holo.alpha(accent, active ? (hot ? 1F : 0.7F)
                            : 0.25F), hot ? 1.2F : 0);
                }
                Holo.drawIn(g, font, text, Holo.XS, x + w / 2, y + (h - Holo.height(Holo.XS)) / 2 + 0.3F,
                        selected ? Holo.INK : active ? accent : Holo.DIM, 0.7F, 0, w - 4);
            }
            default -> {
                int edge = style == Style.DANGER ? Holo.MAGENTA : accent;
                float[] shape = Holo.cut(x, y, w, h, Math.min(2.5F, c), 1 | 2 | 4 | 8);
                if (selected) {
                    Holo.fill(g, shape, Holo.alpha(edge, hot ? 0.38F : 0.28F));
                    Holo.stroke(g, shape, true, Holo.px() * 1.5F, edge, 2F);
                } else {
                    Holo.fill(g, shape, hot ? Holo.alpha(edge, 0.16F) : 0xAA0C1230);
                    Holo.stroke(g, shape, true, Holo.px() * 1.5F, Holo.alpha(edge, active ? (hot ? 1F : 0.75F)
                            : 0.25F), active ? (hot ? 2F : 1F) : 0);
                }
                int color = !active ? Holo.DIM : selected || hot ? Holo.TEXT : style == Style.DANGER ? Holo.MAGENTA
                        : Holo.SOFT;
                float spacing = Holo.width(font, text, Holo.SB, 1.2F) <= w - 8 ? 1.2F : 0F;
                Holo.drawIn(g, font, text, Holo.SB, x + w / 2, y + (h - Holo.height(Holo.SB)) / 2 + 0.3F, color,
                        spacing, 0, w - 6);
            }
        }
    }
}
