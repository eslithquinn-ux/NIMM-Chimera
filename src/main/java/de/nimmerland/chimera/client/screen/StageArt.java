package de.nimmerland.chimera.client.screen;

import net.minecraft.client.gui.GuiGraphics;

/**
 * The lab's logo, the Donor and Base pads and the fusion circle: broken rings with a little glitch (Es picked this
 * design, 2027-01-01). Drawn from lines, no pictures.
 */
final class StageArt {
    private static final double TAU = Math.PI * 2;

    private StageArt() {
    }

    /** Draws in a unit circle that is squashed to an ellipse, so every design lies flat on the floor. */
    private record Pen(GuiGraphics g, float cx, float cy, float rx, float ry, float u) {
        float x(double r, double a) {
            return cx + (float) (Math.cos(a) * r * rx);
        }

        float y(double r, double a) {
            return cy + (float) (Math.sin(a) * r * ry);
        }

        float[] arcPts(double r, double a0, double a1, int n) {
            float[] p = new float[(n + 1) * 2];
            for (int i = 0; i <= n; i++) {
                double a = a0 + (a1 - a0) * i / n;
                p[i * 2] = x(r, a);
                p[i * 2 + 1] = y(r, a);
            }
            return p;
        }

        void ring(double r, float w, int c, float glow) {
            Holo.stroke(g, Holo.ellipse(cx, cy, (float) r * rx, (float) r * ry, 64), true, w, c, glow);
        }

        void arc(double r, double a0, double a1, int n, float w, int c, float glow) {
            Holo.stroke(g, arcPts(r, a0, a1, n), false, w, c, glow);
        }

        void line(float w, int c, float glow, float... p) {
            Holo.stroke(g, p, false, w, c, glow);
        }

    }

    private static int f(int c, float a) {
        return Holo.alpha(c, a);
    }

    private static void broken(Pen p, double r, int seed, int c, float w, float on, long now) {
        java.util.Random k = new java.util.Random(seed);
        double a = 0;
        int part = 0;
        boolean jump = now % 2600 < 160;
        while (a < TAU - 0.05) {
            double len = Math.min(TAU - a, 0.35 + k.nextDouble() * 0.75);
            double gap = 0.05 + k.nextDouble() * 0.09;
            double off = part % 3 == 1 ? 0.045 : part % 4 == 2 ? -0.035 : 0;
            float dx = off == 0 ? 0 : (float) ((jump ? 5 : 2) * Math.signum(off)) * p.u;
            Pen q = new Pen(p.g, p.cx + dx, p.cy, p.rx, p.ry, p.u);
            if (off != 0) {
                new Pen(p.g, p.cx - dx, p.cy, p.rx, p.ry, p.u).arc(r + off, a, a + len - gap, 9, w * 0.6F,
                        f(Holo.MAGENTA, 0.6F * on), 0);
                new Pen(p.g, p.cx + dx * 2.2F, p.cy, p.rx, p.ry, p.u).arc(r + off, a, a + len - gap, 9, w * 0.6F,
                        f(Holo.BLUE, 0.6F * on), 0);
            }
            q.arc(r + off, a, a + len - gap, 9, w, f(c, on), 1.8F);
            a += len;
            part++;
        }
    }

    private static void bits(Pen p, int seed, int n, double r0, double r1, int c, float on, long now) {
        java.util.Random k = new java.util.Random(seed);
        for (int i = 0; i < n; i++) {
            double a = k.nextDouble() * TAU;
            double r = r0 + k.nextDouble() * (r1 - r0);
            float s = (0.8F + k.nextInt(3) * 0.7F) * p.u;
            float wide = s * (1 + k.nextInt(3));
            float al = 0.35F + 0.6F * (float) Math.abs(Math.sin(now / 700.0 + i));
            float x = p.x(r, a);
            float y = p.y(r, a);
            Holo.fill(p.g, new float[] {x, y, x + wide, y, x + wide, y + s, x, y + s},
                    f(i % 4 == 0 ? Holo.BLUE : i % 4 == 1 ? Holo.MAGENTA : c, al * on));
        }
    }

    static void logo(GuiGraphics g, float x, float y, float r, float u, long now) {
        Pen p = new Pen(g, x, y, r, r, u);
        float j = now % 2600 < 160 ? 2.2F * u : 1F * u;
        int[] c = {Holo.MAGENTA, Holo.BLUE, Holo.GOLD};
        for (int k = 0; k < 3; k++) {
            float o = (k - 1) * (k == 2 ? 0 : 1) * 0.8F * u + (k == 0 ? -0.8F * u : k == 1 ? 0.8F * u : 0);
            float a = r * 0.87F;
            float w = k == 2 ? 1.1F : 0.7F;
            int col = f(c[k], k == 2 ? 1 : 0.7F);
            p.line(w, col, k == 2 ? 1.5F : 0, x - a + o, y - r * 0.36F, x - a + o, y - r * 0.5F, x + o, y - r,
                    x + a + o, y - r * 0.5F, x + a + o, y - r * 0.36F);
            p.line(w, col, 0, x - a + o + j, y - r * 0.24F, x - a + o + j, y + r * 0.2F);
            p.line(w, col, 0, x + a + o + j, y - r * 0.24F, x + a + o + j, y + r * 0.2F);
            p.line(w, col, k == 2 ? 1.5F : 0, x - a + o - j / 2, y + r * 0.32F, x - a + o - j / 2, y + r * 0.5F,
                    x + o - j / 2, y + r, x + a + o - j / 2, y + r * 0.5F, x + a + o - j / 2, y + r * 0.32F);
        }
        float q = r * 0.2F;
        Holo.fill(g, new float[] {x - q, y - q, x + q, y - q, x + q, y + q, x - q, y + q}, Holo.VIOLET);
    }

    static void pad(GuiGraphics g, float cx, float cy, float rx, float ry, float u, int c, boolean lit,
                    boolean base, long now) {
        Pen p = new Pen(g, cx, cy, rx, ry, u);
        float on = lit ? 1 : 0.4F;
        broken(p, 0.95, base ? 11 : 5, c, 0.9F, on, now);
        p.ring(0.62, Holo.px(), f(c, 0.5F * on), 0);
        bits(p, base ? 3 : 4, 9, 0.6, 1.1, c, on, now);
    }

    static void circle(GuiGraphics g, float cx, float cy, float rx, float ry, float u, boolean ready,
                       long now) {
        Pen p = new Pen(g, cx, cy, rx, ry, u);
        float on = ready ? 1 : 0.5F;
        broken(p, 0.96, 21, Holo.GOLD, 1.1F, on, now);
        broken(p, 0.74, 8, Holo.VIOLET, 0.8F, on, now + 900);
        p.ring(0.5, Holo.px(), f(Holo.BLUE, 0.6F * on), 0);
        bits(p, 9, 26, 0.55, 1.1, Holo.VIOLET, on, now);
    }
}
