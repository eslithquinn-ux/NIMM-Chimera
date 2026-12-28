/*
 * NIMM Chimera - which parts of a texture a model really shows. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.texture;

import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;

/**
 * Counts, for every pixel of a texture, how many faces of the model show it. Textures hold leftovers no face uses
 * (old eyes, notes, test colours); BasePalette must not take a colour from them.
 *
 * Runs once per generated texture, never per frame.
 */
final class ModelTexels {

    private ModelTexels() {
    }

    /** Faces per pixel, row by row; null if the model can't be read (then every pixel counts the same). */
    static float[] of(PosableModel model, int width, int height) {
        if (model == null || !((Object) model.getRootPart() instanceof ModelPart root)) {
            return null;
        }
        try {
            Counter counter = new Counter(width, height);
            root.visit(new PoseStack(), (pose, path, index, cube) -> cube.compile(pose, counter, 0, 0, -1));
            return counter.any ? counter.faces : null;
        } catch (RuntimeException e) {
            return null; // an unusual model from another mod: the colours still work without this
        }
    }

    /** Takes the corners a cube would draw and marks the rectangle of the texture each face covers. */
    private static final class Counter implements VertexConsumer {
        private final int width;
        private final int height;
        private final float[] faces;
        private boolean any;
        private int corner;
        private float minU;
        private float minV;
        private float maxU;
        private float maxV;

        private Counter(int width, int height) {
            this.width = width;
            this.height = height;
            this.faces = new float[width * height];
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (corner == 0) {
                minU = maxU = u;
                minV = maxV = v;
            } else {
                minU = Math.min(minU, u);
                maxU = Math.max(maxU, u);
                minV = Math.min(minV, v);
                maxV = Math.max(maxV, v);
            }
            if (++corner == 4) {
                corner = 0;
                mark();
            }
            return this;
        }

        private void mark() {
            int x0 = Math.clamp(Math.round(minU * width), 0, width);
            int x1 = Math.clamp(Math.round(maxU * width), 0, width);
            int y0 = Math.clamp(Math.round(minV * height), 0, height);
            int y1 = Math.clamp(Math.round(maxV * height), 0, height);
            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) {
                    faces[y * width + x]++;
                    any = true;
                }
            }
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
