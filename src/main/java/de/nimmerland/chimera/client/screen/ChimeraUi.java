/*
 * NIMM Chimera - "dark alchemy" UI look for the Chimera Lab. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import de.nimmerland.chimera.Chimera;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Dark alchemy on a Nimmerland night sky: ink-blue glass, faint stars, thin gold filigree (double frames, cut corners,
 * diamonds), a turning transmutation circle; the Wish colours stay as accents (head = Lunar lavender, body = Gacha
 * blue, success = Verdant mint). Fills plus five small textures of our own (gui/lab/*), nothing cached per frame.
 */
final class ChimeraUi {

    static final int INK_TOP = 0xF40B0C1A;
    static final int INK_BOTTOM = 0xF41E1A3E;

    static final int GOLD_HI = 0xFFFFE296;
    static final int GOLD = 0xFFDEAA5C;
    static final int GOLD_LO = 0xFF96642C;
    static final int GOLD_DK = 0xFF5A3C1E;

    static final int BLUE = 0xFF60A5FA;
    static final int LAVENDER = 0xFFB79BFA;
    static final int MINT = 0xFF86D9A0;
    static final int ROSE = 0xFFF08A9B;

    static final int TEXT = 0xFFEDE9FE;
    static final int TEXT_SOFT = 0xFFB3ADD6;
    static final int TEXT_DIM = 0xFF7C76A6;
    static final int INK = 0xFF100E20;

    static final int CARD = 0x0EFFFFFF;
    static final int CARD_HOVER = 0x1CFFFFFF;

    private static final ResourceLocation CIRCLE = Chimera.id("textures/gui/lab/circle.png");
    private static final ResourceLocation RING = Chimera.id("textures/gui/lab/ring.png");
    private static final ResourceLocation DISC = Chimera.id("textures/gui/lab/disc.png");
    private static final ResourceLocation GLOW = Chimera.id("textures/gui/lab/glow.png");
    private static final ResourceLocation CORNERS = Chimera.id("textures/gui/lab/corners.png");

    private ChimeraUi() {
    }

    // ---- colours ----

    static int lerp(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int gg = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | (r << 16) | (gg << 8) | bl;
    }

    static int alpha(int color, float a) {
        return ((int) (((color >>> 24) & 255) * Math.max(0, Math.min(1, a))) << 24) | (color & 0xFFFFFF);
    }

    // ---- shapes ----

    /** Filled plate with cut corners (c px), row by row so translucent fills stay even. */
    static void plate(GuiGraphics g, int x, int y, int w, int h, int c, int color) {
        for (int i = 0; i < c; i++) {
            int in = c - i;
            g.fill(x + in, y + i, x + w - in, y + i + 1, color);
            g.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, color);
        }
        g.fill(x, y + c, x + w, y + h - c, color);
    }

    /** 1 px outline of a cut-corner plate. */
    static void plateOutline(GuiGraphics g, int x, int y, int w, int h, int c, int color) {
        g.fill(x + c, y, x + w - c, y + 1, color);
        g.fill(x + c, y + h - 1, x + w - c, y + h, color);
        g.fill(x, y + c, x + 1, y + h - c, color);
        g.fill(x + w - 1, y + c, x + w, y + h - c, color);
        for (int i = 1; i < c; i++) {
            g.fill(x + c - i, y + i, x + c - i + 1, y + i + 1, color);
            g.fill(x + w - c + i - 1, y + i, x + w - c + i, y + i + 1, color);
            g.fill(x + c - i, y + h - 1 - i, x + c - i + 1, y + h - i, color);
            g.fill(x + w - c + i - 1, y + h - 1 - i, x + w - c + i, y + h - i, color);
        }
    }

    /** A filled diamond (rhombus) with radius r, centred on cx, cy. */
    static void diamond(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            g.fill(cx - half, cy + i, cx + half + 1, cy + i + 1, color);
        }
    }

    static void diamondOutline(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            g.fill(cx - half, cy + i, cx - half + 1, cy + i + 1, color);
            g.fill(cx + half, cy + i, cx + half + 1, cy + i + 1, color);
        }
    }

    /** Old helpers, kept for small bits (rows, bars): 2 px rounded rectangle and its outline. */
    static void round(GuiGraphics g, int x, int y, int w, int h, int color) {
        plate(g, x, y, w, h, Math.min(2, Math.min(w, h) / 2), color);
    }

    static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        plateOutline(g, x, y, w, h, 2, color);
    }

    /** Divider  ──•─◇─•──  centred on cx. */
    static void divider(GuiGraphics g, int cx, int y, int half) {
        g.fill(cx - half, y, cx - 7, y + 1, alpha(GOLD_LO, 0.9F));
        g.fill(cx + 8, y, cx + half + 1, y + 1, alpha(GOLD_LO, 0.9F));
        diamondOutline(g, cx, y, 3, GOLD);
        diamond(g, cx - 9, y, 1, GOLD);
        diamond(g, cx + 9, y, 1, GOLD);
    }

    // ---- textures ----

    private static void blit(GuiGraphics g, ResourceLocation tex, float x, float y, float w, float h, int color,
                             int texSize) {
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(((color >> 16) & 255) / 255F, ((color >> 8) & 255) / 255F, (color & 255) / 255F,
                ((color >>> 24) & 255) / 255F);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(w / texSize, h / texSize, 1);
        g.blit(tex, 0, 0, 0, 0, texSize, texSize, texSize, texSize);
        g.pose().popPose();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    /** The transmutation circle (radius r), turning slowly; strength fades it. */
    static void transmutation(GuiGraphics g, float cx, float cy, float r, float degrees, float strength) {
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(degrees));
        blit(g, CIRCLE, -r, -r, r * 2, r * 2, alpha(0xFFFFFFFF, strength), 256);
        g.pose().popPose();
    }

    /** A round soul frame: dark disc + coloured ring with a gold inner line and a diamond on top. */
    static void soul(GuiGraphics g, int cx, int cy, int r, int accent, boolean lit) {
        blit(g, DISC, cx - r, cy - r, r * 2, r * 2, Look.area(0xEE080814), 64);
        blit(g, RING, cx - r, cy - r, r * 2, r * 2, Look.line(alpha(accent, lit ? 1F : 0.45F)), 64);
        diamond(g, cx, cy - r, 2, lit ? accent : alpha(accent, 0.5F));
    }

    /** Soft round glow (additive look on the dark window). */
    static void glow(GuiGraphics g, float cx, float cy, float r, int color) {
        blit(g, GLOW, cx - r, cy - r, r * 2, r * 2, color, 64);
    }

    // ---- window parts ----

    /** The main window: ink night gradient, stars, a double gold frame with cut corners and corner flourishes. */
    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        plate(g, x - 2, y + 2, w + 4, h + 2, 7, 0x50000000);
        // gradient inside the cut-corner shape: the straight middle as a gradient, the corner rows plain
        plate(g, x, y, w, 6, 6, INK_TOP);
        g.fillGradient(x, y + 6, x + w, y + h - 6, INK_TOP, INK_BOTTOM);
        g.fill(x, y + h - 6, x + w, y + h - 6, INK_BOTTOM);
        for (int i = 0; i < 6; i++) {
            g.fill(x + 6 - i, y + h - 1 - i, x + w - 6 + i, y + h - i, INK_BOTTOM);
        }
        glow(g, x + w * 0.2F, y + h * 0.85F, h * 0.55F, 0x223C46A0);
        glow(g, x + w * 0.85F, y + h * 0.1F, h * 0.5F, 0x1E503CAA);
        stars(g, x, y, w, h);
        plateOutline(g, x, y, w, h, 6, GOLD_LO);
        plateOutline(g, x + 2, y + 2, w - 4, h - 4, 5, alpha(GOLD, 0.65F));
        int s = 14;
        RenderSystem.enableBlend();
        g.blit(CORNERS, x + 1, y + 1, s, s, 0, 0, 32, 32, 64, 64);
        g.blit(CORNERS, x + w - 1 - s, y + 1, s, s, 32, 0, 32, 32, 64, 64);
        g.blit(CORNERS, x + 1, y + h - 1 - s, s, s, 0, 32, 32, 32, 64, 64);
        g.blit(CORNERS, x + w - 1 - s, y + h - 1 - s, s, s, 32, 32, 32, 32, 64, 64);
    }

    /** Title crest hanging from the top edge, with the title in gold and lines running out to the corners. */
    static void crest(GuiGraphics g, Font font, int x, int y, int w, Component title) {
        int cx = x + w / 2;
        int tw = font.width(title) + 24;
        int half = tw / 2;
        for (int i = 0; i < 14; i++) {
            int in = i * 6 / 14;
            g.fill(cx - half + in, y + i, cx + half - in, y + i + 1, 0xFF100E22);
        }
        for (int i = 0; i < 14; i++) {
            int in = i * 6 / 14;
            g.fill(cx - half + in, y + i, cx - half + in + 1, y + i + 1, GOLD);
            g.fill(cx + half - in - 1, y + i, cx + half - in, y + i + 1, GOLD);
        }
        g.fill(cx - half + 6, y + 13, cx + half - 6, y + 14, GOLD);
        g.drawString(font, title, cx - font.width(title) / 2, y + 3, GOLD_HI, true);
        g.fill(x + 18, y + 6, cx - half - 6, y + 7, alpha(GOLD_LO, 0.9F));
        g.fill(cx + half + 6, y + 6, x + w - 18, y + 7, alpha(GOLD_LO, 0.9F));
        diamond(g, cx - half - 4, y + 6, 2, GOLD);
        diamond(g, cx + half + 3, y + 6, 2, GOLD);
    }

    private static void stars(GuiGraphics g, int x, int y, int w, int h) {
        long now = System.currentTimeMillis();
        int n = w * h / 700;
        long seed = 0x5EEDL;
        for (int i = 0; i < n; i++) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            int sx = (int) ((seed >>> 33) % (w - 12)) + 6;
            int sy = (int) ((seed >>> 13) % (h - 12)) + 6;
            int kind = (int) ((seed >>> 50) & 7);
            float tw = 0.45F + 0.55F * (float) Math.abs(Math.sin(now / 900.0 + i * 1.7));
            int base = kind == 0 ? LAVENDER : kind == 1 ? GOLD_HI : 0xFFFFFFFF;
            g.fill(x + sx, y + sy, x + sx + 1, y + sy + 1, alpha(base, (kind < 2 ? 0.5F : 0.35F) * tw));
        }
    }

    /** A section of the window: faint glass, gold outline with cut corners, gold title and a divider under it. */
    static void card(GuiGraphics g, Font font, int x, int y, int w, int h, Component title) {
        plate(g, x, y, w, h, 5, CARD);
        plateOutline(g, x, y, w, h, 5, alpha(GOLD_LO, 0.85F));
        if (title != null) {
            label(g, font, title, x + w / 2, y + 4, GOLD);
            divider(g, x + w / 2, y + 15, w / 2 - 10);
        }
    }

    /** Small caps label, centred on centerX (keeps the columns symmetrical). */
    static void label(GuiGraphics g, Font font, Component text, int centerX, int y, int color) {
        String s = text.getString().toUpperCase(java.util.Locale.ROOT);
        g.drawString(font, s, centerX - font.width(s) / 2, y, color, false);
    }

    /** A gold-edged banner centred on centerX; returns its width. */
    static int pill(GuiGraphics g, Font font, int centerX, int y, String text, int color) {
        int w = font.width(text) + 14;
        int x = centerX - w / 2;
        plate(g, x, y, w, 13, 4, 0xF0181208);
        plateOutline(g, x, y, w, 13, 4, alpha(color, 0.95F));
        g.drawString(font, text, x + 7, y + 3, color, false);
        return w;
    }

    /** A Poke dollar coin (drawn, no glyph: the font may lack currency symbols). */
    static void coin(GuiGraphics g, int cx, int cy) {
        for (int dy = -4; dy < 4; dy++) {
            int half = (int) Math.round(Math.sqrt(16 - (dy + 0.5) * (dy + 0.5)));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, GOLD_DK);
        }
        for (int dy = -3; dy < 3; dy++) {
            int half = (int) Math.round(Math.sqrt(9 - (dy + 0.5) * (dy + 0.5)));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, GOLD);
        }
        diamond(g, cx - 1, cy - 1, 1, GOLD_HI);
    }

    static void motto(GuiGraphics g, Font font, int centerX, int y) {
        String m = "One World. One Community. Endless Stories.";
        divider(g, centerX, y - 4, font.width(m) / 2 + 12);
        g.drawString(font, m, centerX - font.width(m) / 2, y, 0xB0A0784C, false);
    }
}
