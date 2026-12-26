/*
 * NIMM Chimera - the three fusion animations, one per tier. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.cobblemon.mod.common.CobblemonSounds;
import de.nimmerland.chimera.genetics.FusionMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Each fusion tier has its own animation (Es, 2026-12-25):
 * <ul>
 * <li><b>Base Fusion</b>, basic with a wow factor (about 3.3 s): donor and base stand on two gold rings, the donor
 * dissolves into streams of light that pour into the base, a gold shockwave pops, the fusion bounces out and a gleam
 * of light sweeps across it.</li>
 * <li><b>Chimera Fusion</b>, the prettiest (about 4.8 s): a transmutation circle draws itself (Roman numerals,
 * hexagram), the two souls orbit inwards trailing violet and blue ribbons, light petals bloom open, and the fusion
 * rises in god rays with motes floating up.</li>
 * <li><b>Chaos Fusion</b>, chaotic and breaking the fourth wall (about 4.4 s): the screen shakes and glitches, the two
 * slam together and their energy cracks the player's screen like glass, a second surge of energy cracks it again, shards fall
 * out into a red void, and then the whole broken pane falls off the screen so the fusion stands clear.</li>
 * </ul>
 * Client only, drawn with the Lab screen's vector kit. Every shape count is fixed (cracks and particles are made once
 * when the screen opens); nothing runs after the screen closes.
 */
final class TierAnimation {

    /** Draws one of the three models (0 donor, 1 base, 2 fusion) centred at x, y. */
    interface Stage {
        void model(int which, float x, float y, float size, float yaw);
    }

    private static final int GOLD = Holo.GOLD;
    private static final int FRAME = Holo.FRAME;
    private static final int VIOLET = Holo.VIOLET;
    private static final int BLUE = Holo.BLUE;
    private static final int MINT = Holo.MINT;
    private static final int RED = 0xFFFF3046;
    private static final int CYAN = 0xFF30F0FF;
    private static final String[] NUMERALS = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI",
            "XII"};

    /**
     * MissingNo. fusions (Es, 2026-12-26: "YES its own fusion animation too"): the Chaos animation, but the screen
     * tears into pixel squares instead of glass, MISSINGNO. junk flashes through, the mon tears in slices and in the
     * end everything falls apart in squares.
     */
    private final boolean corrupt;
    private Font lastFont;
    private final FusionMode tier;
    private final Random random = new Random();
    private final boolean[] played = new boolean[8];

    // Base: the light streams; Chimera: the motes; both: a burst of sparks
    private final float[][] orbs = new float[36][];
    private final float[][] motes = new float[36][];
    private final float[][] sparks = new float[24][];

    // Chaos: two crack webs (impact point + rays of points, in units of the shorter screen side) and the shards
    private final Web[] webs = new Web[2];
    private final List<Shard> shards = new ArrayList<>();

    private record Web(float ix, float iy, float[][] rays, long at) {
    }

    private record Shard(Web web, int ray, int from, int to, long fall, float spin, float drift) {
    }

    /** A piece of the whole broken pane: between two neighbouring rays, from one ring to the next. */
    private record Cell(Web web, int ray, int from, int to, long delay, float spin) {
    }

    private final List<Cell> cells = new ArrayList<>();

    TierAnimation(FusionMode tier) {
        this(tier, false);
    }

    TierAnimation(FusionMode tier, boolean corrupt) {
        this.tier = corrupt ? FusionMode.CHAOS : tier;
        this.corrupt = corrupt;
        for (int i = 0; i < orbs.length; i++) {
            orbs[i] = new float[] {random.nextFloat() * 700, random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1,
                    random.nextFloat()};
        }
        for (int i = 0; i < motes.length; i++) {
            motes[i] = new float[] {random.nextFloat() * 2 - 1, 0.4F + random.nextFloat() * 0.8F, random.nextFloat(),
                    random.nextFloat() * Mth.TWO_PI};
        }
        for (int i = 0; i < sparks.length; i++) {
            sparks[i] = new float[] {random.nextFloat() * Mth.TWO_PI, 0.5F + random.nextFloat(),
                    1.2F + random.nextFloat() * 2F};
        }
        if (tier == FusionMode.CHAOS) {
            webs[0] = web(0.5F + (random.nextFloat() - 0.5F) * 0.12F, 0.45F + (random.nextFloat() - 0.5F) * 0.1F,
                    10, CHAOS_IMPACT);
            webs[1] = web(random.nextBoolean() ? 0.72F : 0.28F, 0.3F + random.nextFloat() * 0.15F, 7, CHAOS_SURGE);
            for (Web w : webs) {
                for (int k = 0; k < w.rays.length; k++) {
                    int[] bands = {0, 2, 5, 39};
                    for (int b = 0; b < 3; b++) {
                        // the outer pieces go first, the ones round the impact last
                        cells.add(new Cell(w, k, bands[b], bands[b + 1], (2 - b) * 90L + random.nextInt(260),
                                (random.nextFloat() - 0.5F) * 0.004F));
                    }
                    if (random.nextFloat() < 0.4F) {
                        int from = 2 + random.nextInt(2);
                        shards.add(new Shard(w, k, from, from + 2 + random.nextInt(2),
                                w.at + 250 + random.nextInt(1400), (random.nextFloat() - 0.5F) * 0.012F,
                                (random.nextFloat() - 0.5F) * 0.15F));
                    }
                }
            }
        }
    }

    // ---- timings (ms) ----

    private static final long BASE_POUR = 700;
    private static final long BASE_POP = 1700;
    private static final long CHIMERA_MEET = 2200;
    private static final long CHIMERA_RISE = 2400;
    private static final long CHAOS_IMPACT = 1400;
    private static final long CHAOS_SURGE = 2400;
    /** Es (2026-12-25): the broken screen falls off afterwards, so the fusion can be seen clearly. */
    private static final long CHAOS_COLLAPSE = 3400;

    long reveal() {
        return switch (tier) {
            case BASE -> BASE_POP;
            case CHIMERA -> CHIMERA_MEET + 150;
            case CHAOS -> CHAOS_IMPACT;
        };
    }

    long done() {
        return switch (tier) {
            case BASE -> 3300;
            case CHIMERA -> 4800;
            case CHAOS -> 4900;
        };
    }

    private long textAt() {
        return switch (tier) {
            case BASE -> 2300;
            case CHIMERA -> 3100;
            case CHAOS -> 2900;
        };
    }

    // ---- drawing ----

    void render(GuiGraphics g, Font font, long t, int width, int height, Stage stage, Component message) {
        lastFont = font;
        Holo.textScale = Mth.clamp(Math.min(width / 480F, height / 270F), 0.8F, 1.6F);
        float cx = width / 2F;
        float cy = height * 0.45F;
        float big = Math.min(width, height) * 0.5F;
        g.pose().pushPose();
        if (tier == FusionMode.CHAOS) {
            float shake = chaosShake(t) * big * 0.06F;
            g.pose().translate((random.nextFloat() - 0.5F) * shake, (random.nextFloat() - 0.5F) * shake, 0);
        }
        Holo.background(g, width, height);
        g.fill(-50, -50, width + 50, height + 50, tier == FusionMode.CHAOS ? 0xC0080306 : 0xA8080712);
        switch (tier) {
            case BASE -> base(g, t, cx, cy, big, width, stage);
            case CHIMERA -> chimera(g, font, t, cx, cy, big, stage);
            case CHAOS -> chaos(g, t, cx, cy, big, width, height, stage);
        }
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0, 0, 1000);
        front(g, t, cx, cy, big, width, height);
        text(g, font, t, cx, cy + big * (tier == FusionMode.CHIMERA ? 0.76F : 0.55F), message);
        g.pose().popPose();
        g.pose().popPose();
    }

    private void model(GuiGraphics g, Stage stage, int which, float x, float y, float size, float yaw) {
        if (size > 1) {
            g.flush();
            stage.model(which, x, y, size, yaw);
        }
    }

    // ---- Base Fusion ----

    private void base(GuiGraphics g, long t, float cx, float cy, float big, int width, Stage stage) {
        float side = width * 0.22F;
        float slide = ease(clamp((t - BASE_POUR) / (float) (BASE_POP - BASE_POUR)));
        float dx = cx - side;
        float bx = Mth.lerp(slide, cx + side, cx);
        float size = big * 0.7F;
        float foot = cy + size * 0.42F;
        // the two gold rings (the donor's fades as it pours out), and the base's glows brighter as it fills
        float drain = clamp((t - BASE_POUR) / (float) (BASE_POP - BASE_POUR));
        ring(g, dx, foot, size * 0.5F, Holo.alpha(VIOLET, 1 - drain));
        ring(g, bx, foot, size * 0.5F * (1 + 0.3F * slide), Holo.lerp(BLUE, GOLD, drain));
        if (t < BASE_POP) {
            Holo.glow(g, bx, cy, size * (0.5F + drain * 0.6F), size * (0.5F + drain * 0.6F),
                    Holo.alpha(GOLD, 0.15F + 0.45F * drain));
            model(g, stage, 0, dx, cy, size * (1 - ease(drain)), 30 + t * 0.02F);
            model(g, stage, 1, bx, cy, size, -30 - t * 0.02F);
            // streams of light: each orb flies on an arc from the donor into the base
            for (float[] orb : orbs) {
                float q = clamp((t - BASE_POUR - orb[0]) / 520F);
                if (q <= 0 || q >= 1) {
                    continue;
                }
                float[] a = arc(dx + orb[1] * size * 0.25F, cy + orb[2] * size * 0.25F, bx, cy, big * 0.35F, q);
                float[] b = arc(dx + orb[1] * size * 0.25F, cy + orb[2] * size * 0.25F, bx, cy, big * 0.35F,
                        Math.max(0, q - 0.12F));
                int color = orb[3] < 0.5F ? VIOLET : orb[3] < 0.8F ? GOLD : MINT;
                Holo.line(g, b[0], b[1], a[0], a[1], 1.6F, Holo.alpha(color, 0.9F), 2.5F);
                Holo.fill(g, Holo.diamond(a[0], a[1], 1.8F), 0xFFFFFFFF);
            }
        } else {
            float grow = clamp((t - BASE_POP) / 650F);
            float fs = big * (0.35F + 0.65F * easeOutBack(grow));
            Holo.glow(g, cx, cy, fs * 0.9F, fs * 0.9F, Holo.alpha(GOLD, 0.35F));
            model(g, stage, 2, cx, cy, fs, 30 + (t - BASE_POP) * 0.03F);
        }
    }

    // ---- Chimera Fusion ----

    private void chimera(GuiGraphics g, Font font, long t, float cx, float cy, float big, Stage stage) {
        float r = big * 0.8F;
        float draw = ease(clamp(t / 900F));
        float glow = t < CHIMERA_MEET ? clamp(t / (float) CHIMERA_MEET) : 1 - 0.5F * clamp((t - CHIMERA_MEET) / 1500F);
        int edge = Holo.lerp(FRAME, MINT, clamp((t - CHIMERA_MEET) / 600F));
        Holo.glow(g, cx, cy, r * 1.25F, r * 1.25F, Holo.alpha(VIOLET, 0.12F + 0.25F * glow));
        // the circle draws itself: outer double ring, ticks, numerals, hexagram, inner ring
        float spin = t * 0.004F;
        Holo.stroke(g, arc(cx, cy, r, -90, -90 + 360 * draw), false, 1.2F, Holo.alpha(edge, 0.95F), 2F);
        Holo.stroke(g, arc(cx, cy, r * 0.93F, 90, 90 + 360 * draw), false, 0.8F, Holo.alpha(GOLD, 0.7F), 0);
        for (int i = 0; i < 48; i++) {
            float a = (float) Math.toRadians(i * 7.5F - spin * 8);
            if (i / 48F > draw) {
                break;
            }
            float in = i % 4 == 0 ? 0.86F : 0.9F;
            Holo.line(g, cx + Mth.cos(a) * r * in, cy + Mth.sin(a) * r * in, cx + Mth.cos(a) * r * 0.93F,
                    cy + Mth.sin(a) * r * 0.93F, 0.6F, Holo.alpha(GOLD, 0.6F), 0);
        }
        for (int i = 0; i < 12; i++) {
            float show = clamp((t - 300 - i * 60) / 300F);
            if (show <= 0) {
                continue;
            }
            float a = (float) Math.toRadians(i * 30 - 90 + spin * 4);
            float nx = cx + Mth.cos(a) * r * 0.79F;
            float ny = cy + Mth.sin(a) * r * 0.79F - Holo.height(Holo.S) / 2;
            Holo.draw(g, font, NUMERALS[i], Holo.S, nx, ny, Holo.alpha(GOLD, show * 0.9F), 0, 0);
        }
        float hex = clamp((t - 500) / 700F);
        for (int k = 0; k < 2; k++) {
            float[] tri = new float[6];
            for (int i = 0; i < 3; i++) {
                float a = (float) Math.toRadians(i * 120 + k * 60 - 90 - spin * 6 * (k == 0 ? 1 : -1));
                tri[i * 2] = cx + Mth.cos(a) * r * 0.68F;
                tri[i * 2 + 1] = cy + Mth.sin(a) * r * 0.68F;
            }
            Holo.stroke(g, tri, true, 0.8F, Holo.alpha(k == 0 ? VIOLET : BLUE, 0.75F * hex), 1.5F);
        }
        Holo.stroke(g, Holo.ellipse(cx, cy, r * 0.4F * hex, r * 0.4F * hex, 48), true, 0.8F,
                Holo.alpha(edge, 0.8F * hex), 1.5F);

        if (t < CHIMERA_MEET + 150) {
            // the two souls orbit inwards, trailing ribbons of light
            for (int who = 0; who < 2; who++) {
                int color = who == 0 ? VIOLET : BLUE;
                for (int k = 14; k > 0; k--) {
                    float[] a = orbit(t - k * 28L, who, cx, cy, r);
                    float[] b = orbit(t - (k - 1) * 28L, who, cx, cy, r);
                    float fade = 1 - k / 14F;
                    Holo.line(g, a[0], a[1], b[0], b[1], 0.6F + 2.4F * fade, Holo.alpha(color, 0.85F * fade), 3F);
                }
                float[] p = orbit(t, who, cx, cy, r);
                model(g, stage, who, p[0], p[1], p[2] * big, (who == 0 ? 30 : -30) + t * 0.12F);
            }
        } else {
            float rise = ease(clamp((t - CHIMERA_RISE) / 900F));
            float fs = big * (0.45F + 0.55F * rise);
            float fy = cy + (1 - rise) * big * 0.18F;
            // god rays behind the fusion
            float rays = clamp((t - CHIMERA_RISE) / 600F);
            for (int i = 0; i < 12; i++) {
                float a = (float) Math.toRadians(i * 30 + t * 0.006F);
                float w = (float) Math.toRadians(1.4F);
                float len = r * (i % 2 == 0 ? 1.25F : 0.95F);
                Holo.fill(g, new float[] {cx, fy, cx + Mth.cos(a - w) * len, fy + Mth.sin(a - w) * len,
                        cx + Mth.cos(a + w) * len, fy + Mth.sin(a + w) * len}, Holo.alpha(0xFFFFEBB8, 0.1F * rays));
            }
            petals(g, t, cx, fy, big);
            Holo.glow(g, cx, fy, fs * 0.8F, fs * 0.8F, Holo.alpha(MINT, 0.3F * rays));
            model(g, stage, 2, cx, fy, fs, 30 + (t - CHIMERA_RISE) * 0.025F);
        }
    }

    /** Where a soul is on its inward spiral: x, y and size (as a share of big). */
    private static float[] orbit(long t, int who, float cx, float cy, float r) {
        float p = clamp((t - 200) / (float) (CHIMERA_MEET - 200));
        float in = (float) Math.pow(1 - p, 0.85F);
        float a = (float) (Math.PI * (who == 0 ? 1 : 0) + p * p * Math.PI * 3.2);
        return new float[] {cx + Mth.cos(a) * r * 0.7F * in, cy + Mth.sin(a) * r * 0.3F * in, 0.6F - 0.35F * p};
    }

    // ---- Chaos Fusion ----

    private float chaosShake(long t) {
        if (t < CHAOS_IMPACT) {
            float p = t / (float) CHAOS_IMPACT;
            return p * p * 0.35F;
        }
        float hit = Math.max(Math.max(decay(t - CHAOS_IMPACT, 600), decay(t - CHAOS_SURGE, 600)),
                decay(t - CHAOS_COLLAPSE, 300) * 0.4F);
        return Math.max(t < CHAOS_COLLAPSE ? 0.06F : 0, hit);
    }

    private void chaos(GuiGraphics g, long t, float cx, float cy, float big, int width, int height, Stage stage) {
        float r = big * 0.95F;
        // a red-black void glow and a circle that stutters (its angle jumps instead of turning)
        Holo.glow(g, cx, cy, r * 1.3F, r * 1.3F, Holo.alpha(RED, 0.18F + 0.2F * clamp(t / (float) CHAOS_IMPACT)));
        float jump = (t / 90) * 37 % 360;
        for (int k = 0; k < 3; k++) {
            float rr = r * (0.55F + 0.2F * k);
            Holo.stroke(g, arc(cx, cy, rr, jump * (k % 2 == 0 ? 1 : -1), jump * (k % 2 == 0 ? 1 : -1) + 300 - k * 40),
                    false, 1F, Holo.alpha(k == 1 ? RED : FRAME, 0.7F), 2F);
        }
        if (t < CHAOS_IMPACT) {
            // jerky lurches towards each other: the positions move in steps, not smoothly
            float p = (float) Math.floor(clamp(t / (float) CHAOS_IMPACT) * 9) / 9F;
            p = p * p;
            float off = width * 0.28F * (1 - p);
            float size = big * (0.6F - 0.2F * p);
            model(g, stage, 0, cx - off, cy, size, 60 + (float) Math.floor(t / 120F) * 25);
            model(g, stage, 1, cx + off, cy, size, -60 - (float) Math.floor(t / 120F) * 25);
        } else {
            // the tear in the middle, and the fusion flickering between its parts until it settles
            float tear = ease(clamp((t - CHAOS_IMPACT) / 300F));
            float[] hole = new float[24];
            for (int i = 0; i < 12; i++) {
                float a = i * Mth.TWO_PI / 12;
                float rr = r * 0.42F * tear * (0.75F + 0.25F * (((i * 7919) % 13) / 13F));
                hole[i * 2] = cx + Mth.cos(a) * rr;
                hole[i * 2 + 1] = cy + Mth.sin(a) * rr * 0.9F;
            }
            float clear = 1 - 0.75F * clamp((t - CHAOS_COLLAPSE) / 800F);
            Holo.fill(g, hole, Holo.alpha(0xFF050002, 0.94F * clear));
            Holo.stroke(g, hole, true, 1F, Holo.alpha(RED, 0.9F * clear), 3F);
            float settle = clamp((t - CHAOS_IMPACT) / 1000F);
            int which = 2;
            if (settle < 1 && random.nextFloat() < 0.45F * (1 - settle)) {
                which = random.nextInt(2);
            }
            float fs = big * (0.5F + 0.5F * ease(clamp((t - CHAOS_IMPACT) / 500F)));
            // the fusion's energy builds up (a flickering red aura) until it bursts and cracks the glass again
            float charge = clamp((t - (CHAOS_SURGE - 700)) / 700F);
            if (t < CHAOS_SURGE && charge > 0) {
                float flicker = 0.75F + 0.25F * random.nextFloat();
                Holo.glow(g, cx, cy, fs * (0.6F + 0.5F * charge), fs * (0.6F + 0.5F * charge),
                        Holo.alpha(RED, 0.55F * charge * flicker));
            }
            float jx = settle < 1 ? (random.nextFloat() - 0.5F) * big * 0.08F * (1 - settle) : 0;
            model(g, stage, which, cx + jx, cy, fs, 30 + (t - CHAOS_IMPACT) * 0.03F);
            if (corrupt) {
                // sliced copies of the model, shifted sideways: the mon itself tears like a broken scanline
                Random rs = new Random(t / 90);
                int bands = rs.nextFloat() < 0.6F ? 1 + rs.nextInt(3) : 0;
                for (int i = 0; i < bands; i++) {
                    int y0 = Math.round(cy - fs * 0.6F + rs.nextFloat() * fs * 1.1F);
                    int h = 2 + rs.nextInt(Math.max(3, Math.round(fs * 0.12F)));
                    float off = (rs.nextFloat() - 0.5F) * fs * 0.35F;
                    g.flush();
                    g.enableScissor(0, y0, width, y0 + h);
                    g.fill(0, y0, width, y0 + h, 0xFF050008);
                    model(g, stage, which, cx + jx + off, cy, fs, 30 + (t - CHAOS_IMPACT) * 0.03F);
                    g.flush();
                    g.disableScissor();
                }
            }
        }
    }

    private Web web(float ix, float iy, int count, long at) {
        float[][] rays = new float[count][];
        for (int k = 0; k < count; k++) {
            float angle = (k + (random.nextFloat() - 0.5F) * 0.6F) * Mth.TWO_PI / count;
            float[] pts = new float[2 * 40];
            float x = 0;
            float y = 0;
            for (int j = 0; j < 40; j++) {
                pts[j * 2] = x;
                pts[j * 2 + 1] = y;
                float step = 0.03F + random.nextFloat() * 0.03F + j * 0.004F;
                angle += (random.nextFloat() - 0.5F) * 0.5F;
                x += Mth.cos(angle) * step;
                y += Mth.sin(angle) * step;
            }
            rays[k] = pts;
        }
        return new Web(ix, iy, rays, at);
    }

    private static float wx(Web w, float[] ray, int j, int width, int height) {
        return w.ix * width + ray[j * 2] * Math.min(width, height);
    }

    private static float wy(Web w, float[] ray, int j, int width, int height) {
        return w.iy * height + ray[j * 2 + 1] * Math.min(width, height);
    }

    /** The cracked "screen": drawn over everything, including the text, as if the player's monitor broke. */
    private void cracks(GuiGraphics g, long t, int width, int height) {
        if (t >= CHAOS_COLLAPSE) {
            collapse(g, t, width, height);
            return;
        }
        // shards that fell out leave a red void behind
        for (Shard s : shards) {
            if (t < s.web.at) {
                continue;
            }
            float[] quad = shard(s, width, height);
            if (t >= s.fall) {
                Holo.fill(g, quad, 0xF0120003);
                Holo.stroke(g, quad, true, 0.8F, Holo.alpha(RED, 0.8F), 2.5F);
                float age = (t - s.fall) / 1000F;
                float drop = 0.5F * 900 * age * age;
                if (drop < height) {
                    float mx = 0;
                    float my = 0;
                    for (int i = 0; i < 4; i++) {
                        mx += quad[i * 2] / 4;
                        my += quad[i * 2 + 1] / 4;
                    }
                    float rot = s.spin * (t - s.fall);
                    float[] moved = new float[8];
                    for (int i = 0; i < 4; i++) {
                        float px = quad[i * 2] - mx;
                        float py = quad[i * 2 + 1] - my;
                        moved[i * 2] = mx + px * Mth.cos(rot) - py * Mth.sin(rot) + s.drift * drop;
                        moved[i * 2 + 1] = my + px * Mth.sin(rot) + py * Mth.cos(rot) + drop;
                    }
                    Holo.fill(g, moved, 0x40C8E8FF);
                    Holo.stroke(g, moved, true, 0.8F, 0xE0FFFFFF, 0);
                }
            } else {
                Holo.fill(g, quad, 0x14C8E8FF);
            }
        }
        for (Web w : webs) {
            if (t < w.at) {
                continue;
            }
            float grow = clamp((t - w.at) / 140F);
            float ix = w.ix * width;
            float iy = w.iy * height;
            Holo.glow(g, ix, iy, 30 * (1 + decay(t - w.at, 400) * 2), 30 * (1 + decay(t - w.at, 400) * 2),
                    Holo.alpha(0xFFFFFFFF, 0.25F + 0.5F * decay(t - w.at, 500)));
            for (float[] ray : w.rays) {
                int n = Math.max(2, Math.round(ray.length / 2F * grow));
                float[] pts = new float[n * 2];
                for (int j = 0; j < n; j++) {
                    pts[j * 2] = wx(w, ray, j, width, height);
                    pts[j * 2 + 1] = wy(w, ray, j, width, height);
                }
                // a dark groove with a bright edge: glass, not a drawn line; thinner further out
                float px = Holo.px();
                int half = Math.min(n, 10);
                Holo.stroke(g, pts, false, px * 2.5F, 0x80000000, 0);
                Holo.stroke(g, java.util.Arrays.copyOf(pts, half * 2), false, px * 1.6F, 0xF8FFFFFF, px * 3);
                Holo.stroke(g, java.util.Arrays.copyOfRange(pts, (half - 1) * 2, n * 2), false, px * 1.1F,
                        0xB0FFFFFF, 0);
            }
            // the spider-web rings between neighbouring rays
            for (int ring : new int[] {2, 5}) {
                if (grow < ring / 8F) {
                    continue;
                }
                for (int k = 0; k < w.rays.length; k++) {
                    if ((k * 7 + ring * 3) % 5 < 2) {
                        continue;
                    }
                    float[] a = w.rays[k];
                    float[] b = w.rays[(k + 1) % w.rays.length];
                    float ax = wx(w, a, ring, width, height);
                    float ay = wy(w, a, ring, width, height);
                    float bx = wx(w, b, ring, width, height);
                    float by = wy(w, b, ring, width, height);
                    float sag = ((k * 31 + ring * 17) % 7 - 3) * 0.8F;
                    float mx = (ax + bx) / 2 + sag;
                    float my = (ay + by) / 2 - sag;
                    Holo.stroke(g, new float[] {ax, ay, mx, my, bx, by}, false, Holo.px() * 1.1F, 0xB0FFFFFF, 0);
                }
            }
        }
    }

    /** The whole cracked pane breaks into its pieces, which tumble down and out of the screen. */
    private void collapse(GuiGraphics g, long t, int width, int height) {
        float px = Holo.px();
        for (Cell c : cells) {
            float age = (t - CHAOS_COLLAPSE - c.delay) / 1000F;
            float[] a = c.web.rays[c.ray];
            float[] b = c.web.rays[(c.ray + 1) % c.web.rays.length];
            int to = Math.min(c.to, a.length / 2 - 1);
            // the outer pieces end where both rays have left the screen
            for (int j = c.from + 1; j <= to; j++) {
                if (!onScreen(c.web, a, j, width, height) && !onScreen(c.web, b, j, width, height)) {
                    to = j;
                    break;
                }
            }
            int mid = (c.from + to) / 2;
            float mx = (wx(c.web, a, mid, width, height) + wx(c.web, b, mid, width, height)) / 2;
            float my = (wy(c.web, a, mid, width, height) + wy(c.web, b, mid, width, height)) / 2;
            float dx = 0;
            float dy = 0;
            float rot = 0;
            if (age > 0) {
                dy = 0.5F * 1100 * age * age;
                dx = (mx - c.web.ix * width) * 0.5F * age;
                rot = c.spin * age * 1000;
            }
            float cos = Mth.cos(rot);
            float sin = Mth.sin(rot);
            int n = to - c.from + 1;
            float[] ra = new float[n * 2];
            float[] rb = new float[n * 2];
            for (int j = 0; j < n; j++) {
                place(ra, j, wx(c.web, a, c.from + j, width, height), wy(c.web, a, c.from + j, width, height), mx, my,
                        dx, dy, cos, sin);
                place(rb, j, wx(c.web, b, c.from + j, width, height), wy(c.web, b, c.from + j, width, height), mx, my,
                        dx, dy, cos, sin);
            }
            float top = Float.MAX_VALUE;
            for (int j = 0; j < n; j++) {
                top = Math.min(top, Math.min(ra[j * 2 + 1], rb[j * 2 + 1]));
            }
            if (top > height + 4) {
                continue;
            }
            int glass = age > 0 ? 0x1CC8E8FF : 0x0AC8E8FF;
            for (int j = 0; j + 1 < n; j++) {
                Holo.fill(g, new float[] {ra[j * 2], ra[j * 2 + 1], ra[j * 2 + 2], ra[j * 2 + 3], rb[j * 2 + 2],
                        rb[j * 2 + 3], rb[j * 2], rb[j * 2 + 1]}, glass);
            }
            Holo.stroke(g, ra, false, px * 1.4F, 0xE8FFFFFF, 0);
            Holo.stroke(g, rb, false, px * 1.4F, 0xE8FFFFFF, 0);
            Holo.line(g, ra[(n - 1) * 2], ra[(n - 1) * 2 + 1], rb[(n - 1) * 2], rb[(n - 1) * 2 + 1], px * 1.1F,
                    0xB0FFFFFF, 0);
        }
    }

    private static boolean onScreen(Web w, float[] ray, int j, int width, int height) {
        float x = wx(w, ray, j, width, height);
        float y = wy(w, ray, j, width, height);
        return x >= 0 && x <= width && y >= 0 && y <= height;
    }

    private static void place(float[] out, int j, float x, float y, float mx, float my, float dx, float dy, float cos,
                              float sin) {
        float px = x - mx;
        float py = y - my;
        out[j * 2] = mx + px * cos - py * sin + dx;
        out[j * 2 + 1] = my + px * sin + py * cos + dy;
    }

    private float[] shard(Shard s, int width, int height) {
        float[] a = s.web.rays[s.ray];
        float[] b = s.web.rays[(s.ray + 1) % s.web.rays.length];
        return new float[] {wx(s.web, a, s.from, width, height), wy(s.web, a, s.from, width, height),
                wx(s.web, a, s.to, width, height), wy(s.web, a, s.to, width, height),
                wx(s.web, b, s.to, width, height), wy(s.web, b, s.to, width, height),
                wx(s.web, b, s.from, width, height), wy(s.web, b, s.from, width, height)};
    }

    /** Glitch bars: horizontal slices in red and cyan, more and more often until the impact, then now and then. */
    private void glitch(GuiGraphics g, long t, int width, int height) {
        if (t > CHAOS_COLLAPSE + 200) {
            return;
        }
        float rate = t < CHAOS_IMPACT ? t / (float) CHAOS_IMPACT : 0.25F + decay(t - CHAOS_SURGE, 500) * 0.75F;
        Random r = new Random(t / 60);
        if (r.nextFloat() > 0.25F + rate) {
            return;
        }
        int bars = 2 + r.nextInt(2 + Math.round(rate * 6));
        for (int i = 0; i < bars; i++) {
            int y = r.nextInt(Math.max(1, height));
            int h = 1 + r.nextInt(Math.max(2, height / 40));
            int off = Math.round((r.nextFloat() - 0.5F) * width * 0.1F);
            int color = switch (r.nextInt(3)) {
                case 0 -> 0x55FF2040;
                case 1 -> 0x4430F0FF;
                default -> 0x99000000;
            };
            g.fill(off, y, width + off, y + h, color);
        }
    }

    // ---- in front of the models ----

    private void front(GuiGraphics g, long t, float cx, float cy, float big, int width, int height) {
        switch (tier) {
            case BASE -> {
                flash(g, t, BASE_POP - 80, BASE_POP + 40, BASE_POP + 380, 0.85F, 0xFFFFF0D0, width, height);
                shockwave(g, t - BASE_POP, cx, cy, big, GOLD);
                shockwave(g, t - BASE_POP - 140, cx, cy, big, MINT);
                burst(g, t - BASE_POP, cx, cy, big);
                // the gleam: a slanted band of light sweeping over the fusion
                float sweep = clamp((t - BASE_POP - 500) / 500F);
                if (sweep > 0 && sweep < 1) {
                    float x = cx - big * 0.6F + sweep * big * 1.2F;
                    float h = big * 0.5F;
                    float w = big * 0.035F;
                    Holo.fill(g, new float[] {x - w, cy + h, x + w * 0.2F, cy - h, x + w * 1.4F, cy - h, x + w * 0.2F,
                            cy + h}, Holo.alpha(0xFFFFF8E8, 0.5F * Mth.sin(sweep * Mth.PI)));
                }
                play(0, t >= BASE_POP, CobblemonSounds.EVOLUTION_UI, 1F);
            }
            case CHIMERA -> {
                flash(g, t, CHIMERA_MEET, CHIMERA_MEET + 150, CHIMERA_MEET + 600, 0.8F, 0xFFF4FFF8, width, height);
                motesUp(g, t, cx, cy, big);
                if (t > CHIMERA_RISE) {
                    twinkles(g, t, cx, cy, big);
                }
                play(0, t >= 400, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F);
                play(1, t >= CHIMERA_MEET, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F);
                play(2, t >= CHIMERA_MEET + 100, CobblemonSounds.EVOLUTION_UI, 1F);
                play(3, t >= CHIMERA_RISE + 300, SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F);
            }
            case CHAOS -> {
                if (corrupt) {
                    glitch(g, t, width, height);
                    flash(g, t, CHAOS_IMPACT - 40, CHAOS_IMPACT, CHAOS_IMPACT + 220, 0.9F, 0xFFF0E0FF, width, height);
                    flash(g, t, CHAOS_SURGE - 60, CHAOS_SURGE, CHAOS_SURGE + 200, 0.35F, 0xFFB040FF, width, height);
                    pixels(g, t, cx, cy, width, height);
                    play(0, t >= CHAOS_IMPACT, SoundEvents.GLASS_BREAK, 0.8F);
                    play(2, t >= CHAOS_SURGE, SoundEvents.GLASS_BREAK, 0.6F);
                    play(4, t >= CHAOS_COLLAPSE, SoundEvents.GLASS_BREAK, 1.1F);
                    return;
                }
                glitch(g, t, width, height);
                flash(g, t, CHAOS_IMPACT - 40, CHAOS_IMPACT, CHAOS_IMPACT + 220, 0.9F, 0xFFFFE0E4, width, height);
                // no punch (Es): the energy alone cracks the glass, as waves rolling out from the fusion
                shockwave(g, t - CHAOS_IMPACT, cx, cy, big, RED);
                shockwave(g, t - CHAOS_SURGE + 160, cx, cy, big, RED);
                shockwave(g, t - CHAOS_SURGE + 60, cx, cy, big, CYAN);
                flash(g, t, CHAOS_SURGE - 60, CHAOS_SURGE, CHAOS_SURGE + 200, 0.35F, 0xFFFF4050, width, height);
                cracks(g, t, width, height);
                play(0, t >= CHAOS_IMPACT, SoundEvents.GLASS_BREAK, 0.8F);
                play(1, t >= CHAOS_IMPACT + 60, SoundEvents.WARDEN_SONIC_BOOM, 1.4F);
                play(2, t >= CHAOS_SURGE, SoundEvents.GLASS_BREAK, 0.6F);
                play(3, t >= CHAOS_SURGE + 200, CobblemonSounds.EVOLUTION_UI, 0.7F);
                play(4, t >= CHAOS_COLLAPSE, SoundEvents.GLASS_BREAK, 1.1F);
            }
        }
    }

    private static final int[] DATA = {0xFF000000, 0xFF6A1FB0, 0xFFB040FF, 0xFFFF3046, 0xFF30F0FF, 0xFFE8E8E8,
            0xFF2A2A2A};
    private static final String[] JUNK = {"MISSINGNO.", "MISSINGNO.", "MISSINGNO.", "ERR 0x00", "??????????",
            "Lv.\u2588\u2588", "#000", "PkMn \u2591\u2592\u2593", "0xFF", "?"};

    /** MissingNo.: the screen tears into square pixels that spread from the fusion, then everything falls apart. */
    private void pixels(GuiGraphics g, long t, float cx, float cy, int width, int height) {
        if (t < CHAOS_IMPACT - 300) {
            return;
        }
        float cell = Math.max(6, height / 22F);
        int cols = (int) Math.ceil(width / cell);
        int rows = (int) Math.ceil(height / cell);
        float reach = (float) Math.hypot(width, height) * 0.5F;
        float spread = 0.05F * clamp((t - (CHAOS_IMPACT - 300)) / 300F)
                + 0.3F * ease(clamp((t - CHAOS_IMPACT) / 500F))
                + 0.75F * ease(clamp((t - CHAOS_SURGE) / 600F));
        long step = t / 110;
        for (int i = 0; i < cols; i++) {
            for (int j = 0; j < rows; j++) {
                Random h = new Random(i * 7919L + j * 104729L + 17);
                float x = i * cell;
                float y = j * cell;
                float d = (float) Math.hypot(x + cell / 2 - cx, y + cell / 2 - cy) / reach;
                float h1 = h.nextFloat();
                if (d > spread * (0.55F + 0.9F * h.nextFloat()) || h1 > 0.5F) {
                    continue;
                }
                float dy = 0;
                float dx = 0;
                if (t >= CHAOS_COLLAPSE) {
                    float age = (t - CHAOS_COLLAPSE - h.nextFloat() * 350) / 1000F;
                    if (age > 0) {
                        dy = 0.5F * 1300 * age * age;
                        dx = (x - cx) * 0.4F * age;
                    }
                    if (y + dy > height + 2) {
                        continue;
                    }
                }
                Random f = new Random(i * 31L + j * 977L + step * 13L);
                int kind = (int) (h.nextFloat() * 5 + (f.nextFloat() < 0.25F ? f.nextInt(5) : 0)) % 5;
                float x0 = x + dx;
                float y0 = y + dy;
                switch (kind) {
                    case 0 -> { // the missing-texture checker
                        float q = cell / 2;
                        g.fill(Math.round(x0), Math.round(y0), Math.round(x0 + cell), Math.round(y0 + cell), 0xFF000000);
                        g.fill(Math.round(x0), Math.round(y0), Math.round(x0 + q), Math.round(y0 + q), 0xFFF800F8);
                        g.fill(Math.round(x0 + q), Math.round(y0 + q), Math.round(x0 + cell), Math.round(y0 + cell),
                                0xFFF800F8);
                    }
                    case 1, 2 -> g.fill(Math.round(x0), Math.round(y0), Math.round(x0 + cell), Math.round(y0 + cell),
                            DATA[(int) (h.nextFloat() * DATA.length + f.nextInt(2)) % DATA.length]);
                    case 3 -> g.fill(Math.round(x0 - cell * 1.5F), Math.round(y0 + cell * 0.3F),
                            Math.round(x0 + cell * 2.5F), Math.round(y0 + cell * 0.7F),
                            Holo.alpha(DATA[2 + f.nextInt(3)], 0.85F));
                    default -> { // a void square with a lone bright pixel row, like a broken sprite
                        g.fill(Math.round(x0), Math.round(y0), Math.round(x0 + cell), Math.round(y0 + cell), 0xF0050008);
                        g.fill(Math.round(x0), Math.round(y0 + cell * 0.4F), Math.round(x0 + cell),
                                Math.round(y0 + cell * 0.55F), 0xFFE8E8E8);
                    }
                }
            }
        }
        // MISSINGNO. text and junk data flashing through
        if (t >= CHAOS_IMPACT - 200 && t < CHAOS_COLLAPSE + 700 && lastFont != null) {
            Random r = new Random(step * 7 + 3);
            int n = r.nextFloat() < 0.75F ? 1 + r.nextInt(3) : 0;
            for (int k = 0; k < n; k++) {
                String s = JUNK[r.nextInt(JUNK.length)];
                float sc = 1.5F + r.nextInt(3);
                float tx = r.nextFloat() * (width - 80);
                float ty = r.nextFloat() * (height - 20);
                g.pose().pushPose();
                g.pose().translate(tx, ty, 0);
                g.pose().scale(sc, sc, 1);
                g.drawString(lastFont, s, 1, 0, 0xFFFF3046, false);
                g.drawString(lastFont, s, -1, 0, 0xFF30F0FF, false);
                g.drawString(lastFont, s, 0, 0, 0xFFFFFFFF, false);
                g.pose().popPose();
            }
        }
    }

    private static String scramble(String s, long t) {
        Random r = new Random(t / 90);
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            b.append(c != ' ' && r.nextFloat() < 0.18F ? "?#%\u2588\u2592".charAt(r.nextInt(5)) : c);
        }
        return b.toString();
    }

    private void text(GuiGraphics g, Font font, long t, float cx, float y, Component message) {
        float show = clamp((t - textAt()) / 500F);
        if (show <= 0) {
            return;
        }
        String title = Component.translatable("gui.nimm_chimera.animation.title." + tier.name().toLowerCase())
                .getString();
        if (corrupt) {
            title = scramble("MissingNo. Chaos Fusion", t);
        }
        int color = switch (tier) {
            case BASE -> GOLD;
            case CHIMERA -> Holo.lerp(MINT, GOLD, 0.35F);
            case CHAOS -> 0xFFFFFFFF;
        };
        float spacing = tier == FusionMode.CHIMERA ? 2 + 6 * (1 - ease(show)) : 2;
        if (tier == FusionMode.CHAOS) {
            Random r = new Random(t / 70);
            float j = r.nextFloat() < 0.3F ? 3 : 1;
            Holo.draw(g, font, title, Holo.TITLE, cx - j, y + (r.nextFloat() - 0.5F) * j, Holo.alpha(RED, show * 0.8F),
                    spacing, 0);
            Holo.draw(g, font, title, Holo.TITLE, cx + j, y - (r.nextFloat() - 0.5F) * j,
                    Holo.alpha(CYAN, show * 0.7F), spacing, 0);
        }
        Holo.draw(g, font, title, Holo.TITLE, cx, y, Holo.alpha(color, show), spacing, 0);
        float my = y + Holo.height(Holo.TITLE) + 4 * Holo.textScale;
        Holo.draw(g, font, message.getString(), Holo.M, cx, my, Holo.alpha(Holo.TEXT, show), 0, 0);
        if (t >= done()) {
            float blink = 0.6F + 0.4F * Mth.sin((t - done()) / 300F);
            Holo.draw(g, font, Component.translatable("gui.fusionmon.animation.continue").getString(), Holo.S, cx,
                    my + Holo.height(Holo.M) + 6 * Holo.textScale, Holo.alpha(Holo.SOFT, blink), 0, 0);
        }
    }

    // ---- shared pieces ----

    private static void ring(GuiGraphics g, float x, float y, float r, int color) {
        Holo.stroke(g, Holo.ellipse(x, y, r, r * 0.28F, 40), true, 1F, color, 2F);
        Holo.stroke(g, Holo.ellipse(x, y, r * 0.8F, r * 0.22F, 40), true, 0.6F, Holo.alpha(color, 0.6F), 0);
    }

    private static void flash(GuiGraphics g, long t, long from, long peak, long end, float max, int color, int width,
                              int height) {
        if (t < from || t >= end) {
            return;
        }
        float a = t < peak ? (t - from) / (float) Math.max(1, peak - from) : 1 - (t - peak) / (float) (end - peak);
        g.fill(-50, -50, width + 50, height + 50, Holo.alpha(color, a * max));
    }

    private static void shockwave(GuiGraphics g, long age, float cx, float cy, float big, int color) {
        if (age < 0 || age > 700) {
            return;
        }
        float p = age / 700F;
        float r = big * (0.15F + 1.3F * ease(p));
        Holo.stroke(g, Holo.ellipse(cx, cy, r, r, 64), true, 2F * (1 - p) + 0.5F, Holo.alpha(color, 1 - p), 4F);
    }

    private void burst(GuiGraphics g, long age, float cx, float cy, float big) {
        if (age < 0 || age > 1200) {
            return;
        }
        float life = age / 1200F;
        float d = big * (1 - (1 - life) * (1 - life)) * 0.8F;
        for (float[] s : sparks) {
            float x = cx + Mth.cos(s[0]) * d * s[1];
            float y = cy + Mth.sin(s[0]) * d * s[1];
            Holo.fill(g, Holo.diamond(x, y, s[2] * (1 - life * 0.6F)), Holo.alpha(GOLD, 1 - life));
        }
    }

    private void petals(GuiGraphics g, long t, float cx, float cy, float big) {
        float open = ease(clamp((t - CHIMERA_MEET) / 700F));
        float fade = 1 - clamp((t - CHIMERA_MEET - 500) / 600F);
        if (open <= 0 || fade <= 0) {
            return;
        }
        for (int layer = 0; layer < 2; layer++) {
            float len = big * (layer == 0 ? 0.95F : 0.65F) * open;
            float wid = big * (layer == 0 ? 0.13F : 0.1F) * open;
            int color = layer == 0 ? MINT : VIOLET;
            for (int i = 0; i < 12; i++) {
                float a = (float) Math.toRadians(i * 30 + layer * 15 + (t - CHIMERA_MEET) * (layer == 0 ? 0.03F
                        : -0.045F));
                float ux = Mth.cos(a);
                float uy = Mth.sin(a);
                float[] leaf = {cx + ux * big * 0.06F, cy + uy * big * 0.06F,
                        cx + ux * len * 0.5F - uy * wid, cy + uy * len * 0.5F + ux * wid,
                        cx + ux * len, cy + uy * len,
                        cx + ux * len * 0.5F + uy * wid, cy + uy * len * 0.5F - ux * wid};
                Holo.fill(g, leaf, Holo.alpha(color, 0.28F * fade));
                Holo.stroke(g, leaf, true, 0.7F, Holo.alpha(GOLD, 0.8F * fade), 1.5F);
            }
        }
    }

    private void motesUp(GuiGraphics g, long t, float cx, float cy, float big) {
        float on = clamp((t - CHIMERA_RISE) / 500F);
        if (on <= 0) {
            return;
        }
        for (float[] m : motes) {
            float travel = big * 1.3F;
            float y0 = ((t - CHIMERA_RISE) * 0.00012F * m[1] * travel + m[2] * travel) % travel;
            float y = cy + big * 0.55F - y0;
            float x = cx + m[0] * big * 0.75F + Mth.sin(t * 0.002F + m[3]) * big * 0.04F;
            float life = y0 / travel;
            float a = on * Mth.sin(life * Mth.PI);
            Holo.fill(g, Holo.diamond(x, y, 1.2F + m[1]), Holo.alpha(m[2] < 0.5F ? GOLD : MINT, a));
        }
    }

    private static void twinkles(GuiGraphics g, long t, float cx, float cy, float big) {
        for (int i = 0; i < 10; i++) {
            float phase = ((t + i * 371L) % 1100) / 1100F;
            long round = (t + i * 371L) / 1100;
            float a = (i * 2.399F + round * 1.7F) % Mth.TWO_PI;
            float rr = big * (0.35F + 0.15F * ((i * 7 + round * 3) % 5) / 4F);
            float x = cx + Mth.cos(a) * rr;
            float y = cy + Mth.sin(a) * rr;
            float shine = Mth.sin(phase * Mth.PI);
            float arm = 1 + 3.5F * shine;
            int color = Holo.alpha(i % 2 == 0 ? 0xFFFFFFFF : GOLD, shine * 0.9F);
            Holo.line(g, x - arm, y, x + arm, y, 0.6F, color, 1.5F);
            Holo.line(g, x, y - arm, x, y + arm, 0.6F, color, 1.5F);
        }
    }

    private void play(int slot, boolean when, SoundEvent sound, float pitch) {
        if (when && !played[slot]) {
            played[slot] = true;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, 0.8F));
        }
    }

    // ---- maths ----

    /** A point on a circle arc from a0 to a1 degrees (as a polyline). */
    private static float[] arc(float cx, float cy, float r, float a0, float a1) {
        int n = Math.max(2, (int) (Math.abs(a1 - a0) / 6) + 2);
        float[] pts = new float[n * 2];
        for (int i = 0; i < n; i++) {
            double a = Math.toRadians(a0 + (a1 - a0) * i / (n - 1));
            pts[i * 2] = cx + (float) Math.cos(a) * r;
            pts[i * 2 + 1] = cy + (float) Math.sin(a) * r;
        }
        return pts;
    }

    /** A point on a raised arc (quadratic curve) from (x0, y0) to (x1, y1) at q. */
    private static float[] arc(float x0, float y0, float x1, float y1, float lift, float q) {
        float mx = (x0 + x1) / 2;
        float my = Math.min(y0, y1) - lift;
        float u = 1 - q;
        return new float[] {u * u * x0 + 2 * u * q * mx + q * q * x1, u * u * y0 + 2 * u * q * my + q * q * y1};
    }

    private static float clamp(float v) {
        return Mth.clamp(v, 0F, 1F);
    }

    private static float ease(float p) {
        float q = 1 - p;
        return 1 - q * q * q;
    }

    private static float decay(long age, long length) {
        if (age < 0 || age > length) {
            return 0;
        }
        float p = 1 - age / (float) length;
        return p * p;
    }

    private static float easeOutBack(float p) {
        float c1 = 1.70158F;
        float q = p - 1F;
        return 1F + (c1 + 1) * q * q * q + c1 * q * q;
    }
}
