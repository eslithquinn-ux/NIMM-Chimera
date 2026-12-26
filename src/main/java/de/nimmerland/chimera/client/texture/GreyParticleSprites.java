/*
 * NIMM Chimera - grey copies of particle pictures. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.texture;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.MapCodec;

import de.nimmerland.chimera.Chimera;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Adds to the particle atlas a grey copy of every particle picture (textures/particle of every mod), so a fusion's
 * particles can be drawn in any colour with their shading kept (FusionParticles). Made once when textures load
 * (start-up, F3+T), never while playing. Also keeps each picture's average colour.
 * Wired by assets/minecraft/atlases/particles.json (source type nimm_chimera:grey_particles).
 */
public final class GreyParticleSprites implements SpriteSource {

    public static final GreyParticleSprites INSTANCE = new GreyParticleSprites();
    public static final MapCodec<GreyParticleSprites> CODEC = MapCodec.unit(INSTANCE);
    public static SpriteSourceType type;

    private static final FileToIdConverter PARTICLES = new FileToIdConverter("textures/particle", ".png");
    /** Original sprite id → {r, g, b (average colour, 0..1), average brightness of the grey copy}. */
    private static final Map<ResourceLocation, float[]> AVERAGE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, ResourceLocation> GREY_IDS = new ConcurrentHashMap<>();

    private GreyParticleSprites() {
    }

    /** The grey copy's sprite id for a particle picture. */
    public static ResourceLocation grey(ResourceLocation sprite) {
        return GREY_IDS.computeIfAbsent(sprite, id -> Chimera.id("grey/" + id.getNamespace() + "/" + id.getPath()));
    }

    public static float[] average(ResourceLocation sprite) {
        return AVERAGE.get(sprite);
    }

    @Override
    public void run(ResourceManager resources, Output output) {
        PARTICLES.listMatchingResources(resources).forEach((file, resource) -> {
            ResourceLocation id = PARTICLES.fileToId(file);
            if (id.getNamespace().equals(Chimera.MOD_ID)) {
                return;
            }
            ResourceLocation greyId = grey(id);
            output.add(greyId, loader -> {
                SpriteContents contents = loader.loadSprite(greyId, resource);
                if (contents != null) {
                    AVERAGE.put(id, toGrey(contents.getOriginalImage()));
                }
                return contents;
            });
        });
    }

    /** Turns the picture grey in place (brightest pixel = white); returns {avg r, g, b, avg grey}. */
    static float[] toGrey(NativeImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        double max = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int abgr = image.getPixelRGBA(x, y);
                if ((abgr >>> 24) >= 16) {
                    max = Math.max(max, luminance(abgr));
                }
            }
        }
        double r = 0, g = 0, b = 0, grey = 0, weight = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int abgr = image.getPixelRGBA(x, y);
                int alpha = abgr >>> 24;
                double value = max > 0 ? luminance(abgr) / max : 0;
                if (alpha >= 16) {
                    double w = alpha / 255.0;
                    r += w * (abgr & 0xFF) / 255.0;
                    g += w * ((abgr >> 8) & 0xFF) / 255.0;
                    b += w * ((abgr >> 16) & 0xFF) / 255.0;
                    grey += w * value;
                    weight += w;
                }
                int v = (int) Math.round(Math.min(1, value) * 255);
                image.setPixelRGBA(x, y, alpha << 24 | v << 16 | v << 8 | v);
            }
        }
        if (weight <= 0) {
            return new float[] {1, 1, 1, 1};
        }
        return new float[] {(float) (r / weight), (float) (g / weight), (float) (b / weight),
                (float) (grey / weight)};
    }

    private static double luminance(int abgr) {
        return 0.299 * (abgr & 0xFF) + 0.587 * ((abgr >> 8) & 0xFF) + 0.114 * ((abgr >> 16) & 0xFF);
    }

    @Override
    public SpriteSourceType type() {
        return type;
    }
}
