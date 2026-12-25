/*
 * NIMM Chimera - Nimmerland UI look (same family as NIMM Mail). Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The Nimmerland "night sky" look shared with NIMM Mail: indigo glass, a soft starfield, the Wish colours as accents
 * (Gacha blue, Lunar lavender, Verdant mint), plus Chimera's own DNA helix. Only fills, no textures, nothing cached
 * per frame beyond a few ints.
 */
final class ChimeraUi {

    static final int SKY_TOP = 0xF2121430;
    static final int SKY_BOTTOM = 0xF2231A48;
    static final int EDGE = 0xFF3B3473;
    static final int EDGE_GLOW = 0x55B79BFA;

    static final int BLUE = 0xFF60A5FA;
    static final int LAVENDER = 0xFFB79BFA;
    static final int MINT = 0xFF86D9A0;
    static final int ROSE = 0xFFF08A9B;
    static final int GOLD = 0xFFF5C96B;

    static final int TEXT = 0xFFEDE9FE;
    static final int TEXT_SOFT = 0xFFB3ADD6;
    static final int TEXT_DIM = 0xFF7C76A6;

    static final int CARD = 0x1FFFFFFF;
    static final int CARD_HOVER = 0x33FFFFFF;
    static final int CARD_SELECTED = 0x40B79BFA;
    static final int FIELD = 0x80090A1E;
    static final int FIELD_EDGE = 0x55B79BFA;

    private ChimeraUi() {
    }

    /** Filled rectangle with 2px rounded corners (no overlapping fills, so translucent colours stay even). */
    static void round(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 2, y, x + w - 2, y + 1, color);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, color);
        g.fill(x, y + 2, x + w, y + h - 2, color);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
    }

    static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 2, y, x + w - 2, y + 1, color);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
        g.fill(x, y + 2, x + 1, y + h - 2, color);
        g.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
        g.fill(x + 1, y + 1, x + 2, y + 2, color);
        g.fill(x + w - 2, y + 1, x + w - 1, y + 2, color);
        g.fill(x + 1, y + h - 2, x + 2, y + h - 1, color);
        g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, color);
    }

    static void circle(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy < r; dy++) {
            double fy = dy + 0.5;
            int half = (int) Math.round(Math.sqrt(r * r - fy * fy));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
        }
    }

    /** Horizontal Gacha -> Lunar -> Verdant gradient line. */
    static void wishLine(GuiGraphics g, int x, int y, int w, int alpha) {
        for (int i = 0; i < w; i += 2) {
            float t = i / (float) Math.max(1, w - 1);
            int c = t < 0.5F ? lerp(BLUE, LAVENDER, t * 2) : lerp(LAVENDER, MINT, (t - 0.5F) * 2);
            g.fill(x + i, y, x + Math.min(i + 2, w), y + 1, (alpha << 24) | (c & 0xFFFFFF));
        }
    }

    static int lerp(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int gg = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | (r << 16) | (gg << 8) | bl;
    }

    static int alpha(int color, float a) {
        return ((int) (((color >>> 24) & 255) * a) << 24) | (color & 0xFFFFFF);
    }

    /** The main window: night gradient, starfield, aurora glow, soft lavender rim and a drop shadow. */
    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        round(g, x - 2, y + 2, w + 4, h + 4, 0x40000000);
        g.fillGradient(x, y + 2, x + w, y + h - 2, SKY_TOP, SKY_BOTTOM);
        g.fill(x + 2, y, x + w - 2, y + 1, SKY_TOP);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, SKY_TOP);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, SKY_BOTTOM);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, SKY_BOTTOM);
        stars(g, x, y, w, h);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + 28, 0x22B79BFA, 0x00B79BFA);
        outline(g, x, y, w, h, EDGE);
        g.fill(x + 3, y + 1, x + w - 3, y + 2, EDGE_GLOW);
    }

    private static void stars(GuiGraphics g, int x, int y, int w, int h) {
        long now = System.currentTimeMillis();
        int n = w * h / 900;
        long seed = 0x5EEDL;
        for (int i = 0; i < n; i++) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            int sx = (int) ((seed >>> 33) % (w - 6)) + 3;
            int sy = (int) ((seed >>> 13) % (h - 6)) + 3;
            int kind = (int) ((seed >>> 50) & 7);
            float tw = 0.45F + 0.55F * (float) Math.abs(Math.sin(now / 900.0 + i * 1.7));
            int base = kind == 0 ? LAVENDER : kind == 1 ? BLUE : 0xFFFFFFFF;
            g.fill(x + sx, y + sy, x + sx + 1, y + sy + 1, alpha(base, (kind < 2 ? 0.55F : 0.35F) * tw));
        }
    }

    /** Glass card (a section of the window). */
    static void card(GuiGraphics g, int x, int y, int w, int h) {
        round(g, x, y, w, h, 0x14FFFFFF);
        outline(g, x, y, w, h, 0x26B79BFA);
    }

    /** Small caps section label, centred on centerX (keeps the columns symmetrical). */
    static void label(GuiGraphics g, Font font, Component text, int centerX, int y, int color) {
        String s = text.getString().toUpperCase(java.util.Locale.ROOT);
        g.drawString(font, s, centerX - font.width(s) / 2, y, color, false);
    }

    /** Rounded pill centred on centerX; returns its width. */
    static int pill(GuiGraphics g, Font font, int centerX, int y, String text, int color) {
        int w = font.width(text) + 10;
        int x = centerX - w / 2;
        round(g, x, y, w, 12, alpha(color, 0.22F));
        outline(g, x, y, w, 12, alpha(color, 0.75F));
        g.drawString(font, text, x + 5, y + 2, color, false);
        return w;
    }

    /** A Poke dollar coin (drawn, no glyph: the font may lack currency symbols). */
    static void coin(GuiGraphics g, int cx, int cy) {
        circle(g, cx, cy, 4, 0xFFB8862F);
        circle(g, cx, cy, 3, GOLD);
        g.fill(cx - 1, cy - 2, cx + 1, cy + 2, 0xFFB8862F);
    }

    /**
     * A DNA double helix between two points (horizontal), the strands in the Wish colours, with rungs. Phase moves
     * with time, so it gently turns; cost is a few dozen 1px fills.
     */
    static void helix(GuiGraphics g, int x1, int x2, int cy, int amplitude, float alphaScale) {
        double phase = (System.currentTimeMillis() % 4000L) / 4000.0 * Math.PI * 2;
        int length = Math.max(1, x2 - x1);
        for (int x = x1; x <= x2; x++) {
            double t = (x - x1) / 11.0 + phase;
            int y1 = cy + (int) Math.round(Math.sin(t) * amplitude);
            int y2 = cy - (int) Math.round(Math.sin(t) * amplitude);
            boolean front = Math.cos(t) > 0;
            float fade = Math.min(1F, Math.min(x - x1, x2 - x) / 8F + 0.25F) * alphaScale;
            int a = lerp(BLUE, LAVENDER, (x - x1) / (float) length);
            int b = lerp(MINT, LAVENDER, (x - x1) / (float) length);
            g.fill(x, y1, x + 1, y1 + 1, alpha(a, (front ? 1F : 0.45F) * fade));
            g.fill(x, y2, x + 1, y2 + 1, alpha(b, (front ? 0.45F : 1F) * fade));
            if ((x - x1) % 6 == 0 && Math.abs(y1 - y2) > 1) {
                g.fill(x, Math.min(y1, y2) + 1, x + 1, Math.max(y1, y2), alpha(TEXT_SOFT, 0.22F * fade));
            }
        }
    }

    static void motto(GuiGraphics g, Font font, int centerX, int y) {
        String m = "One World. One Community. Endless Stories.";
        g.drawString(font, m, centerX - font.width(m) / 2, y, 0x99B3ADD6, false);
    }
}
