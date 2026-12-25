/*
 * NIMM Chimera - "cyberpunk alchemy, holographic" drawing kit for the Chimera Lab screen. Licensed under the MIT
 * license (see LICENSE).
 */
package de.nimmerland.chimera.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.nimmerland.chimera.Chimera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Colours come from the Chimera Lab block (gold, ink blue, lavender and blue flasks, mint crystal).
 *
 * Smooth vector drawing for the GUI: anti-aliased lines (a 1-screen-pixel soft fringe), soft neon glows (a wide fringe
 * fading out), filled convex shapes, cut-corner panels, hexagons and ellipses, all as plain coloured quads in float
 * GUI coordinates; plus the Cinzel fonts (SIL OFL, the same family as CobbleGacha's screens) with letter spacing,
 * and two textures of our own drawn with linear filtering (the nebula background and a round glow).
 *
 * Nothing is cached per frame and nothing runs outside the open screen: a full Lab frame is a few thousand vertices.
 * The quads are batched: they go out together when the next text, texture or model is drawn (Minecraft's buffer
 * source switches render types in order), so a frame costs a few dozen draw calls, not one per shape.
 */
final class Holo {

    // The Chimera Lab block's own palette: gold metal, ink-blue base, lavender (head/donor) and blue (body/base)
    // flasks, the mint crystal (the fusion)
    static final int FRAME = 0xFFDEAA5C;
    static final int GOLD = 0xFFFFE296;
    static final int GOLD_LO = 0xFF96642C;
    static final int VIOLET = 0xFFB79BFA;
    static final int BLUE = 0xFF7EB8FF;
    static final int MINT = 0xFF86D9A0;
    static final int MAGENTA = 0xFFF08A9B;
    static final int ROSE = 0xFFF08A9B;
    static final int TEXT = 0xFFEDE9FE;
    static final int SOFT = 0xFFB3ADD6;
    static final int DIM = 0xFF7C76A6;
    static final int INK = 0xFF121020;
    static final int GLASS = 0xA00C0B1C;
    static final int ROW = 0x8C17152B;
    static final int EDGE = 0xFF5A4A3A;

    static final ResourceLocation XS = Chimera.id("holo_xs");
    static final ResourceLocation S = Chimera.id("holo_s");
    static final ResourceLocation SB = Chimera.id("holo_sb");
    static final ResourceLocation M = Chimera.id("holo_m");
    static final ResourceLocation L = Chimera.id("holo_l");
    static final ResourceLocation TITLE = Chimera.id("holo_title");
    static final ResourceLocation HERO = Chimera.id("holo_hero");

    private static final ResourceLocation BACKGROUND = Chimera.id("textures/gui/lab/holo_bg.png");
    private static final ResourceLocation GLOW = Chimera.id("textures/gui/lab/glow.png");
    private static final Set<ResourceLocation> SMOOTHED = new HashSet<>();

    /** Text scale of the current frame (the screen sets it from its layout unit: small windows get smaller text). */
    static float textScale = 1F;

    private Holo() {
    }

    // ---- colours ----

    static int alpha(int color, float a) {
        return ((int) (((color >>> 24) & 255) * Math.max(0, Math.min(1, a))) << 24) | (color & 0xFFFFFF);
    }

    static int lerp(int a, int b, float t) {
        int aa = (a >>> 24) & 255;
        int ba = (b >>> 24) & 255;
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return ((int) (aa + (ba - aa) * t) << 24) | (r << 16) | (g << 8) | bl;
    }

    /** One screen pixel in GUI units (the soft edge of every line). */
    static float px() {
        return 1F / (float) Minecraft.getInstance().getWindow().getGuiScale();
    }

    // ---- text ----

    static Component text(String s, ResourceLocation font) {
        return Component.literal(s).withStyle(style -> style.withFont(font));
    }

    static float width(Font font, String s, ResourceLocation face, float spacing) {
        if (spacing == 0) {
            return font.width(text(s, face)) * textScale;
        }
        // drawn letter by letter (no kerning), so measured the same way
        float w = 0;
        for (int i = 0; i < s.length(); i++) {
            w += font.width(text(String.valueOf(s.charAt(i)), face));
        }
        return (w + spacing * Math.max(0, s.length() - 1)) * textScale;
    }

    /** Height of a line of this face, scaled (the ttf sizes in assets/nimm_chimera/font). */
    static float height(ResourceLocation face) {
        int size = face == XS ? 6 : face == S || face == SB ? 7 : face == M ? 8 : face == L ? 10 : face == TITLE ? 13
                : 16;
        return size * textScale;
    }

    /**
     * Draws s (upper case) with its top-left (align -1), top-centre (0) or top-right (1) at x, y; spacing = extra
     * letter spacing in font pixels.
     */
    static float draw(GuiGraphics g, Font font, String s, ResourceLocation face, float x, float y, int color,
                      float spacing, int align) {
        s = s.toUpperCase(Locale.ROOT);
        float w = width(font, s, face, spacing);
        if (align == 0) {
            x -= w / 2;
        } else if (align > 0) {
            x -= w;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(textScale, textScale, 1);
        if (spacing == 0) {
            g.drawString(font, text(s, face), 0, 0, color, false);
        } else {
            float cx = 0;
            for (int i = 0; i < s.length(); i++) {
                String ch = String.valueOf(s.charAt(i));
                g.pose().pushPose();
                g.pose().translate(cx, 0, 0);
                g.drawString(font, text(ch, face), 0, 0, color, false);
                g.pose().popPose();
                cx += font.width(text(ch, face)) + spacing;
            }
        }
        g.pose().popPose();
        return w;
    }

    /** s cut with "…" to fit maxWidth (GUI units) in this face. */
    static String fit(Font font, String s, ResourceLocation face, float spacing, float maxWidth) {
        s = s.toUpperCase(Locale.ROOT);
        if (width(font, s, face, spacing) <= maxWidth) {
            return s;
        }
        while (s.length() > 1 && width(font, s + "…", face, spacing) > maxWidth) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }

    // ---- quads ----

    private static VertexConsumer buffer(GuiGraphics g) {
        return g.bufferSource().getBuffer(RenderType.gui());
    }

    private static void quad(VertexConsumer v, Matrix4f m, float x1, float y1, int c1, float x2, float y2, int c2,
                             float x3, float y3, int c3, float x4, float y4, int c4) {
        // RenderType.gui() culls back faces: keep every quad facing the screen whatever order the points come in
        float cross = (x2 - x1) * (y3 - y1) - (y2 - y1) * (x3 - x1);
        if (cross > 0) {
            v.addVertex(m, x1, y1, 0).setColor(c1);
            v.addVertex(m, x4, y4, 0).setColor(c4);
            v.addVertex(m, x3, y3, 0).setColor(c3);
            v.addVertex(m, x2, y2, 0).setColor(c2);
            return;
        }
        v.addVertex(m, x1, y1, 0).setColor(c1);
        v.addVertex(m, x2, y2, 0).setColor(c2);
        v.addVertex(m, x3, y3, 0).setColor(c3);
        v.addVertex(m, x4, y4, 0).setColor(c4);
    }

    /** A band along the segment between offsets in..out from its centre line, both sides, cIn fading to cOut. */
    private static void band(VertexConsumer v, Matrix4f m, float x1, float y1, float x2, float y2, float in,
                             float out, int cIn, int cOut) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-4F) {
            return;
        }
        float nx = -dy / len;
        float ny = dx / len;
        for (int side = -1; side <= 1; side += 2) {
            float ix = nx * in * side;
            float iy = ny * in * side;
            float ox = nx * out * side;
            float oy = ny * out * side;
            quad(v, m, x1 + ix, y1 + iy, cIn, x1 + ox, y1 + oy, cOut, x2 + ox, y2 + oy, cOut, x2 + ix, y2 + iy, cIn);
        }
    }

    /** An anti-aliased line, width w; glow &gt; 0 adds a soft neon halo that wide. */
    static void line(GuiGraphics g, float x1, float y1, float x2, float y2, float w, int color, float glow) {
        VertexConsumer v = buffer(g);
        Matrix4f m = g.pose().last().pose();
        segment(v, m, x1, y1, x2, y2, w, color, glow);
    }

    private static void segment(VertexConsumer v, Matrix4f m, float x1, float y1, float x2, float y2, float w,
                                int color, float glow) {
        float aa = px();
        float half = w / 2;
        int clear = color & 0xFFFFFF;
        if (glow > 0) {
            band(v, m, x1, y1, x2, y2, half, half + glow, alpha(color, 0.28F), clear);
        }
        band(v, m, x1, y1, x2, y2, 0, half, color, color);
        band(v, m, x1, y1, x2, y2, half, half + aa, color, clear);
    }

    /** A polyline through the points (x0, y0, x1, y1, ...), closed back to the first point if closed. */
    static void stroke(GuiGraphics g, float[] pts, boolean closed, float w, int color, float glow) {
        VertexConsumer v = buffer(g);
        Matrix4f m = g.pose().last().pose();
        int n = pts.length / 2;
        for (int i = 0; i < (closed ? n : n - 1); i++) {
            int j = (i + 1) % n;
            segment(v, m, pts[i * 2], pts[i * 2 + 1], pts[j * 2], pts[j * 2 + 1], w, color, glow);
        }
    }

    /** Fills a convex shape (a fan from the first point). */
    static void fill(GuiGraphics g, float[] pts, int color) {
        fill(g, pts, color, color, 0, 0, false);
    }

    /** Fills a convex shape with a gradient: c0 at a0 to c1 at a1 along x (horizontal) or y. */
    static void fill(GuiGraphics g, float[] pts, int c0, int c1, float a0, float a1, boolean horizontal) {
        VertexConsumer v = buffer(g);
        Matrix4f m = g.pose().last().pose();
        int n = pts.length / 2;
        for (int i = 1; i < n - 1; i++) {
            int ca = shade(pts, 0, c0, c1, a0, a1, horizontal);
            int cb = shade(pts, i, c0, c1, a0, a1, horizontal);
            int cc = shade(pts, i + 1, c0, c1, a0, a1, horizontal);
            quad(v, m, pts[0], pts[1], ca, pts[i * 2], pts[i * 2 + 1], cb, pts[i * 2 + 2], pts[i * 2 + 3], cc,
                    pts[i * 2 + 2], pts[i * 2 + 3], cc);
        }
    }

    private static int shade(float[] pts, int i, int c0, int c1, float a0, float a1, boolean horizontal) {
        if (c0 == c1 || a1 == a0) {
            return c0;
        }
        float p = horizontal ? pts[i * 2] : pts[i * 2 + 1];
        return lerp(c0, c1, Math.max(0, Math.min(1, (p - a0) / (a1 - a0))));
    }

    // ---- shapes ----

    /**
     * A rectangle with 45° cut corners of size c; cuts = which corners are cut, bits 1 = top-left, 2 = top-right,
     * 4 = bottom-right, 8 = bottom-left.
     */
    static float[] cut(float x, float y, float w, float h, float c, int cuts) {
        float tl = (cuts & 1) != 0 ? c : 0;
        float tr = (cuts & 2) != 0 ? c : 0;
        float br = (cuts & 4) != 0 ? c : 0;
        float bl = (cuts & 8) != 0 ? c : 0;
        return new float[] {x + tl, y, x + w - tr, y, x + w, y + tr, x + w, y + h - br, x + w - br, y + h, x + bl,
                y + h, x, y + h - bl, x, y + tl};
    }

    static float[] hexagon(float cx, float cy, float r, float degrees) {
        float[] pts = new float[12];
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(degrees + 60 * i);
            pts[i * 2] = cx + (float) (r * Math.cos(a));
            pts[i * 2 + 1] = cy + (float) (r * Math.sin(a));
        }
        return pts;
    }

    static float[] diamond(float cx, float cy, float r) {
        return new float[] {cx, cy - r, cx + r, cy, cx, cy + r, cx - r, cy};
    }

    static float[] ellipse(float cx, float cy, float rx, float ry, int segments) {
        float[] pts = new float[segments * 2];
        for (int i = 0; i < segments; i++) {
            double a = Math.PI * 2 * i / segments;
            pts[i * 2] = cx + (float) (rx * Math.cos(a));
            pts[i * 2 + 1] = cy + (float) (ry * Math.sin(a));
        }
        return pts;
    }

    // ---- textures ----

    private static void smooth(ResourceLocation texture) {
        if (SMOOTHED.add(texture)) {
            Minecraft.getInstance().getTextureManager().getTexture(texture).setFilter(true, false);
        }
    }

    /** The nebula background, covering the whole screen (cropped, never stretched). */
    static void background(GuiGraphics g, int width, int height) {
        g.flush();
        smooth(BACKGROUND);
        float tw = 1280;
        float th = 720;
        float scale = Math.max(width / tw, height / th);
        float w = tw * scale;
        float h = th * scale;
        g.pose().pushPose();
        g.pose().translate((width - w) / 2, (height - h) / 2, 0);
        g.pose().scale(scale, scale, 1);
        g.blit(BACKGROUND, 0, 0, 0, 0, 1280, 720, 1280, 720);
        g.pose().popPose();
    }

    /** A soft round glow of radius r. */
    static void glow(GuiGraphics g, float cx, float cy, float rx, float ry, int color) {
        // blit draws at once: the quads still waiting must go first
        g.flush();
        smooth(GLOW);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(((color >> 16) & 255) / 255F, ((color >> 8) & 255) / 255F, (color & 255) / 255F,
                ((color >>> 24) & 255) / 255F);
        g.pose().pushPose();
        g.pose().translate(cx - rx, cy - ry, 0);
        g.pose().scale(rx * 2 / 64F, ry * 2 / 64F, 1);
        g.blit(GLOW, 0, 0, 0, 0, 64, 64, 64, 64);
        g.pose().popPose();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    // ---- window parts ----

    /**
     * A glass panel: dark translucent fill, a sheen fading down from the top, a thin neon edge with a soft glow,
     * cut corners where cuts says and HUD brackets on the other corners.
     */
    static void panel(GuiGraphics g, float x, float y, float w, float h, float c, int cuts, int edge) {
        float[] shape = cut(x, y, w, h, c, cuts);
        fill(g, shape, GLASS);
        float sheen = Math.min(h, 14 * c / 6);
        fill(g, cut(x, y, w, sheen, c, cuts & 3), alpha(edge, 0.10F), alpha(edge, 0F), y, y + sheen, false);
        stroke(g, shape, true, px(), alpha(edge, 0.6F), 1.2F);
        float b = Math.min(8, Math.min(w, h) / 4);
        float t = 0.9F;
        int k = alpha(edge, 1F);
        if ((cuts & 1) == 0) {
            stroke(g, new float[] {x, y + b, x, y, x + b, y}, false, t, k, 1.5F);
        }
        if ((cuts & 2) == 0) {
            stroke(g, new float[] {x + w - b, y, x + w, y, x + w, y + b}, false, t, k, 1.5F);
        }
        if ((cuts & 4) == 0) {
            stroke(g, new float[] {x + w, y + h - b, x + w, y + h, x + w - b, y + h}, false, t, k, 1.5F);
        }
        if ((cuts & 8) == 0) {
            stroke(g, new float[] {x + b, y + h, x, y + h, x, y + h - b}, false, t, k, 1.5F);
        }
    }

    /** A panel's header: the title with spacing, a fading line to the right edge and an optional tag at the end. */
    static void header(GuiGraphics g, Font font, float x, float y, float w, String title, String tag, int color) {
        float tw = draw(g, font, title, SB, x, y, color, 1.6F, -1);
        float tagW = tag != null ? draw(g, font, tag, XS, x + w, y + 1, DIM, 0.8F, 1) + 4 : 0;
        float ly = y + height(SB) / 2;
        line(g, x + tw + 4, ly, x + w - tagW, ly, px(), alpha(color, 0.3F), 0);
    }

    /** A thin divider line with a diamond on its left end. */
    static void divider(GuiGraphics g, float x, float y, float w, int color) {
        line(g, x + 3, y, x + w, y, px(), alpha(color, 0.25F), 0);
        fill(g, diamond(x + 1, y, 1.3F), alpha(color, 0.8F));
    }

    /** A rounded type/info chip with centred text. */
    static void chip(GuiGraphics g, Font font, float cx, float y, float w, float h, String s, int color) {
        float r = h / 2;
        float[] pts = new float[16 * 2 + 4];
        int i = 0;
        for (int k = 0; k <= 8; k++) {
            double a = Math.PI / 2 + Math.PI * k / 8;
            pts[i++] = cx - w / 2 + r + (float) (r * Math.cos(a));
            pts[i++] = y + r - (float) (r * Math.sin(a));
        }
        for (int k = 0; k <= 8; k++) {
            double a = -Math.PI / 2 + Math.PI * k / 8;
            if (i + 1 < pts.length) {
                pts[i++] = cx + w / 2 - r + (float) (r * Math.cos(a));
                pts[i++] = y + r - (float) (r * Math.sin(a));
            }
        }
        fill(g, pts, alpha(color, 0.25F));
        stroke(g, pts, true, px() * 1.5F, alpha(color, 0.9F), 0);
        draw(g, font, s, XS, cx, y + (h - height(XS)) / 2 - 0.3F, TEXT, 0.8F, 0);
    }

    /** The Poke dollar coin: a gold ring with a diamond. */
    static void coin(GuiGraphics g, float cx, float cy, float r) {
        stroke(g, ellipse(cx, cy, r, r, 24), true, 0.9F, GOLD, 1.2F);
        fill(g, diamond(cx, cy, r * 0.45F), GOLD);
    }
}
