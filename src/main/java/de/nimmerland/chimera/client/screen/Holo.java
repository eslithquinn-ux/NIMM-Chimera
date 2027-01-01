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
 * GUI coordinates; plus text in Minecraft's own font at a few pixel-exact sizes, with letter spacing,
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

    // Text sizes (Minecraft's own font, see size)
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

    /**
     * Es (2026-12-27): "cant we just do regular font? nothing fancy". Every text is Minecraft's own font; a "face" is
     * now only a size (XS..HERO), drawn by scaling the normal font. Letter-spaced labels stay letter-spaced.
     */
    private static ResourceLocation face(ResourceLocation face, float spacing) {
        return face;
    }

    /**
     * How big a face is next to Minecraft's normal 8-pixel font. All small text is the font's own size, so it is crisp
     * and even at every GUI scale; only the title is 1.5x and the big fusion name 2x. The tiny labels (XS) are about
     * 3/4, rounded so each font pixel still covers whole screen pixels (2 of 3 at GUI scale 3).
     */
    private static float size(ResourceLocation face) {
        if (face == XS) {
            float screen = textScale * (float) Minecraft.getInstance().getWindow().getGuiScale();
            if (screen <= 1) {
                return 1F;
            }
            // up to 2 screen pixels, rounding would give the full size again and the labels would not fit their boxes
            return screen <= 2.1F ? 0.75F : Math.round(0.75F * screen) / screen;
        }
        return face == TITLE ? 1.5F : face == HERO ? 2F : 1F;
    }

    /** Letter spacing for the pixel font (the old fonts wanted more). */
    private static float spacing(ResourceLocation face, float spacing) {
        return face == TITLE || face == HERO ? spacing * 0.5F : spacing * 0.3F;
    }

    private static String cased(String s, ResourceLocation face) {
        return face == TITLE || face == HERO ? s.toUpperCase(Locale.ROOT) : s;
    }

    static Component text(String s, ResourceLocation font) {
        return Component.literal(s);
    }

    static float width(Font font, String s, ResourceLocation face, float spacing) {
        s = cased(s, face);
        ResourceLocation real = face(face, spacing);
        spacing = spacing(face, spacing);
        face = real;
        float k = size(face);
        if (spacing == 0) {
            return font.width(text(s, face)) * k * textScale;
        }
        // drawn letter by letter (no kerning), so measured the same way
        float w = 0;
        for (int i = 0; i < s.length(); i++) {
            w += font.width(text(String.valueOf(s.charAt(i)), face));
        }
        return (w + spacing * Math.max(0, s.length() - 1)) * k * textScale;
    }

    /** Height of a line of this face, scaled (Minecraft's font is 8 pixels high, letters 7). */
    static float height(ResourceLocation face) {
        return 8 * size(face) * textScale;
    }

    /**
     * Draws s (upper case) with its top-left (align -1), top-centre (0) or top-right (1) at x, y; spacing = extra
     * letter spacing in font pixels.
     */
    static float draw(GuiGraphics g, Font font, String s, ResourceLocation face, float x, float y, int color,
                      float spacing, int align) {
        float w = width(font, s, face, spacing);
        s = cased(s, face);
        ResourceLocation real = face(face, spacing);
        spacing = spacing(face, spacing);
        face = real;
        if (align == 0) {
            x -= w / 2;
        } else if (align > 0) {
            x -= w;
        }
        g.pose().pushPose();
        float k = size(face);
        g.pose().translate(x, y, 0);
        g.pose().scale(textScale * k, textScale * k, 1);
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

    /** Like draw, but never wider than maxWidth: Es wants no word cut off, so a long text gets smaller instead. */
    static float drawIn(GuiGraphics g, Font font, String s, ResourceLocation face, float x, float y, int color,
                        float spacing, int align, float maxWidth) {
        float w = width(font, s, face, spacing);
        if (w <= maxWidth) {
            return draw(g, font, s, face, x, y, color, spacing, align);
        }
        w = width(font, s, face, 0);
        float k = Math.min(1F, maxWidth / w);
        g.pose().pushPose();
        g.pose().translate(x, y + height(face) * (1 - k) / 2, 0);
        g.pose().scale(k, k, 1);
        draw(g, font, s, face, 0, 0, color, 0, align);
        g.pose().popPose();
        return w * k;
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
        // Es (2026-12-27): "little cracks in the corners, it should be glowing all around". Each segment is its own
        // band, so the outside of every bend had a wedge-shaped gap; fill it with a round join
        for (int i = closed ? 0 : 1; i < (closed ? n : n - 1); i++) {
            int prev = (i + n - 1) % n;
            int next = (i + 1) % n;
            join(v, m, pts[prev * 2], pts[prev * 2 + 1], pts[i * 2], pts[i * 2 + 1], pts[next * 2], pts[next * 2 + 1],
                    w, color, glow);
        }
    }

    /** The outside of the bend at (x, y) between the segments from (ax, ay) and to (bx, by), as a pie of rings. */
    private static void join(VertexConsumer v, Matrix4f m, float ax, float ay, float x, float y, float bx, float by,
                             float w, int color, float glow) {
        double a1 = Math.atan2(y - ay, x - ax);
        double a2 = Math.atan2(by - y, bx - x);
        double turn = a2 - a1;
        while (turn > Math.PI) {
            turn -= 2 * Math.PI;
        }
        while (turn < -Math.PI) {
            turn += 2 * Math.PI;
        }
        if (Math.abs(turn) < 1e-3) {
            return;
        }
        // the outside is to the right of the direction of travel for a left turn, and the other way round
        double side = turn > 0 ? -Math.PI / 2 : Math.PI / 2;
        double from = a1 + side;
        int steps = Math.max(2, (int) Math.ceil(Math.abs(turn) / (Math.PI / 8)));
        float half = w / 2;
        float aa = px();
        int clear = color & 0xFFFFFF;
        for (int k = 0; k < steps; k++) {
            double t0 = from + turn * k / steps;
            double t1 = from + turn * (k + 1) / steps;
            float c0 = (float) Math.cos(t0), s0 = (float) Math.sin(t0);
            float c1 = (float) Math.cos(t1), s1 = (float) Math.sin(t1);
            ring(v, m, x, y, c0, s0, c1, s1, 0, half, color, color);
            ring(v, m, x, y, c0, s0, c1, s1, half, half + aa, color, clear);
            if (glow > 0) {
                ring(v, m, x, y, c0, s0, c1, s1, half, half + glow, alpha(color, 0.28F), clear);
            }
        }
    }

    private static void ring(VertexConsumer v, Matrix4f m, float x, float y, float c0, float s0, float c1, float s1,
                             float in, float out, int cIn, int cOut) {
        quad(v, m, x + c0 * in, y + s0 * in, cIn, x + c0 * out, y + s0 * out, cOut, x + c1 * out, y + s1 * out, cOut,
                x + c1 * in, y + s1 * in, cIn);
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
     * An alchemist's panel (v0.7, Es: "more alchemy style and less modern"): dark ink glass with a faint warm sheen, a
     * double gold frame (dark outer line, bright inner line with a soft glow) and a gold flourish with a diamond in
     * every corner. cuts is kept for the layout's corner hints; the frame itself is square, like an engraved plate.
     */
    static void panel(GuiGraphics g, float x, float y, float w, float h, float c, int cuts, int edge) {
        float[] shape = cut(x, y, w, h, 0, 0);
        fill(g, shape, GLASS);
        float sheen = Math.min(h, 16 * c / 6);
        fill(g, cut(x, y, w, sheen, 0, 0), alpha(edge, 0.08F), alpha(edge, 0F), y, y + sheen, false);
        stroke(g, shape, true, px() * 1.5F, alpha(GOLD_LO, 0.95F), 0);
        float in = Math.min(2.5F, Math.min(w, h) / 12);
        stroke(g, cut(x + in, y + in, w - 2 * in, h - 2 * in, 0, 0), true, px() * 1.2F, alpha(edge, 0.85F), 1.1F);
        float r = Math.min(5.5F, Math.min(w, h) / 6);
        flourish(g, x + in, y + in, 1, 1, r, edge);
        flourish(g, x + w - in, y + in, -1, 1, r, edge);
        flourish(g, x + w - in, y + h - in, -1, -1, r, edge);
        flourish(g, x + in, y + h - in, 1, -1, r, edge);
    }

    /** A corner flourish: two quarter arcs curling into the panel and a small gold diamond. */
    static void flourish(GuiGraphics g, float x, float y, int dx, int dy, float r, int color) {
        for (int k = 0; k < 2; k++) {
            float rr = r * (k == 0 ? 0.6F : 1F);
            float[] arc = new float[2 * 9];
            for (int i = 0; i <= 8; i++) {
                double a = Math.PI / 2 * i / 8;
                arc[2 * i] = x + dx * (float) (rr - rr * Math.cos(a));
                arc[2 * i + 1] = y + dy * (float) (rr - rr * Math.sin(a));
            }
            stroke(g, arc, false, px() * 1.2F, alpha(color, k == 0 ? 0.9F : 0.45F), 0);
        }
        fill(g, diamond(x + dx * r * 0.28F, y + dy * r * 0.28F, r * 0.22F), GOLD);
    }

    /**
     * A panel's header: the title in gold small caps in the middle, filigree lines with diamonds to both sides, and
     * an optional tag at the right end. x..x+w is the panel's inner width.
     */
    static void header(GuiGraphics g, Font font, float x, float y, float w, String title, String tag, int color) {
        float cx = x + w / 2;
        float tw = width(font, title, M, 2.4F);
        draw(g, font, title, M, cx, y - 1, color, 2.4F, 0);
        float tagW = tag != null ? draw(g, font, tag, XS, x + w, y + 1, DIM, 0.8F, 1) + 3 : 0;
        float ly = y - 1 + height(M) / 2;
        float left = x + 6;
        float right = x + w - tagW;
        if (cx - tw / 2 - 6 > left) {
            line(g, left, ly, cx - tw / 2 - 7, ly, px(), alpha(color, 0.45F), 0);
            fill(g, diamond(cx - tw / 2 - 4, ly, 1.4F), alpha(color, 0.9F));
        }
        if (right > cx + tw / 2 + 6) {
            line(g, cx + tw / 2 + 7, ly, right, ly, px(), alpha(color, 0.45F), 0);
            fill(g, diamond(cx + tw / 2 + 4, ly, 1.4F), alpha(color, 0.9F));
        }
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
        drawIn(g, font, s, XS, cx, y + (h - height(XS)) / 2 + 0.4F * textScale, TEXT, 0.8F, 0, w - h * 0.7F);
    }

    /** The Poke dollar coin: a gold ring with a diamond. */
    static void coin(GuiGraphics g, float cx, float cy, float r) {
        stroke(g, ellipse(cx, cy, r, r, 24), true, 0.9F, GOLD, 1.2F);
        fill(g, diamond(cx, cy, r * 0.45F), GOLD);
    }
}
