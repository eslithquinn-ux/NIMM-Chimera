/*
 * NIMM Chimera - MissingNo. corrupted textures. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.texture;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Corrupts any texture like a Game Boy sprite gone wrong (Es: "missingno corrupts the mon"): blocks of the skin swap
 * places, some turn into the purple and black missing-texture checker or MissingNo. data colours, a few are simply
 * gone. Works on any texture size and any model's UV layout, so it fits every species from any mod or datapack. Only
 * blocks that are mostly painted are touched (empty UV space stays empty). Same seed, same result. Pure Java, run once
 * per fusion texture (FusionTextures caches the result).
 */
public final class CorruptedPixels {

    private static final int MAGENTA = 0xFFF800F8;
    private static final int[] DATA = {0xFF000000, 0xFF6A1FB0, 0xFFB040FF, 0xFF30F0FF, 0xFFE8E8E8, 0xFFFF3046};

    private CorruptedPixels() {
    }

    /** Corrupts ARGB pixels in place. */
    public static void corrupt(int[] argb, int width, int height, long seed) {
        if (width < 8 || height < 8 || argb.length < width * height) {
            return;
        }
        SplittableRandom random = new SplittableRandom(seed ^ 0x4D495353494E47L);
        int b = Math.max(2, Math.min(width, height) / 32);
        List<int[]> blocks = new ArrayList<>();
        for (int y = 0; y + b <= height; y += b) {
            for (int x = 0; x + b <= width; x += b) {
                if (painted(argb, width, x, y, b) * 10 >= b * b * 7) {
                    blocks.add(new int[] {x, y});
                }
            }
        }
        if (blocks.size() < 4) {
            return;
        }
        int[] source = argb.clone();
        // swapped blocks
        for (int i = blocks.size() / 6; i > 0; i--) {
            int[] to = blocks.get(random.nextInt(blocks.size()));
            int[] from = blocks.get(random.nextInt(blocks.size()));
            copy(source, argb, width, from[0], from[1], to[0], to[1], b);
        }
        // missing-texture checkers and data colours
        for (int i = Math.max(1, blocks.size() / 14); i > 0; i--) {
            int[] at = blocks.get(random.nextInt(blocks.size()));
            if (random.nextBoolean()) {
                int h = Math.max(1, b / 2);
                for (int y = 0; y < b; y++) {
                    for (int x = 0; x < b; x++) {
                        argb[(at[1] + y) * width + at[0] + x] = (x < h) == (y < h) ? MAGENTA : 0xFF000000;
                    }
                }
            } else {
                fill(argb, width, at[0], at[1], b, DATA[random.nextInt(DATA.length)]);
            }
        }
        // a few holes
        for (int i = Math.max(1, blocks.size() / 30); i > 0; i--) {
            int[] at = blocks.get(random.nextInt(blocks.size()));
            fill(argb, width, at[0], at[1], b, 0);
        }
        // broken scanlines: short rows shifted sideways
        for (int i = Math.max(1, height / 32); i > 0; i--) {
            int y = random.nextInt(height);
            int shift = (random.nextBoolean() ? 1 : -1) * (b + random.nextInt(b * 3));
            int x0 = random.nextInt(width);
            int len = Math.min(width - x0, b * (4 + random.nextInt(8)));
            for (int x = x0; x < x0 + len; x++) {
                int sx = Math.floorMod(x - shift, width);
                int px = source[y * width + sx];
                if ((px >>> 24) > 0 && (argb[y * width + x] >>> 24) > 0) {
                    argb[y * width + x] = px;
                }
            }
        }
    }

    private static int painted(int[] argb, int width, int x0, int y0, int b) {
        int count = 0;
        for (int y = y0; y < y0 + b; y++) {
            for (int x = x0; x < x0 + b; x++) {
                if ((argb[y * width + x] >>> 24) > 127) {
                    count++;
                }
            }
        }
        return count;
    }

    private static void copy(int[] from, int[] to, int width, int fx, int fy, int tx, int ty, int b) {
        for (int y = 0; y < b; y++) {
            System.arraycopy(from, (fy + y) * width + fx, to, (ty + y) * width + tx, b);
        }
    }

    private static void fill(int[] argb, int width, int x0, int y0, int b, int color) {
        for (int y = y0; y < y0 + b; y++) {
            java.util.Arrays.fill(argb, y * width + x0, y * width + x0 + b, color);
        }
    }
}
