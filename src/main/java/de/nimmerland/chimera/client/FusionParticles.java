/*
 * NIMM Chimera - fusion particles in the fusion's colours. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector4f;

import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;

import de.nimmerland.chimera.client.model.FusionGraft;

import de.nimmerland.chimera.client.texture.GreyParticleSprites;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * Es (2026-12-26): "all fusions who have particles or flames etc will always adjust the colors to fit the model for all
 * fusions in general". The particles a Pokémon's own model sends out (Magcargo's lava bubbles, Gastly's smoke,
 * Lucario's aura, flames of addon mons...) come from its animations; on a fusion they now take the colours its body
 * texture was repainted with: each particle colour goes the same way as the closest colour of the body (orange lava on
 * a body whose orange became blue turns blue). Attack and Poké Ball effects keep their colours.
 *
 * How, without work per tick: when a fusion texture is made (FusionTextures), how its colours changed is kept here
 * (at most 64 colour pairs). The particle is drawn from a grey copy of its picture (GreyParticleSprites, made once
 * when textures load) tinted with the new colour, which keeps its shading and brightness. Colour answers are cached.
 */
public final class FusionParticles {

    private static final int MAX_PAIRS = 64;

    /** A fusion texture's colour changes: from[i] became to[i] (RGB). */
    public record Colours(int[] from, int[] to, Map<Integer, Integer> cache) {

        /** The new colour for a particle colour (RGB, cached by 5 bits per channel). */
        int map(int rgb) {
            int key = (rgb >> 3) & 0x1F1F1F;
            Integer cached = cache.get(key);
            if (cached != null) {
                return cached;
            }
            int result = nearest(rgb);
            if (cache.size() < 4096) {
                cache.put(key, result);
            }
            return result;
        }

        /** The new colour for a pixel of a layer: the mapped colour at the pixel's own brightness. */
        public int mapKeepingBrightness(int rgb) {
            int target = map(rgb);
            int max = Math.max((rgb >> 16) & 0xFF, Math.max((rgb >> 8) & 0xFF, rgb & 0xFF));
            int targetMax = Math.max((target >> 16) & 0xFF, Math.max((target >> 8) & 0xFF, target & 0xFF));
            if (targetMax == 0) {
                return target;
            }
            double k = (double) max / targetMax;
            int r = (int) Math.min(255, Math.round(((target >> 16) & 0xFF) * k));
            int g = (int) Math.min(255, Math.round(((target >> 8) & 0xFF) * k));
            int b = (int) Math.min(255, Math.round((target & 0xFF) * k));
            return r << 16 | g << 8 | b;
        }

        private int nearest(int rgb) {
            boolean colourful = saturation(rgb) > 0.2;
            int best = -1;
            long bestDistance = Long.MAX_VALUE;
            for (int pass = 0; pass < 2 && best < 0; pass++) {
                for (int i = 0; i < from.length; i++) {
                    // a coloured particle follows a coloured part of the body if there is one
                    if (pass == 0 && colourful && saturation(from[i]) <= 0.2) {
                        continue;
                    }
                    long distance = distance(rgb, from[i]);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = i;
                    }
                }
            }
            return best < 0 ? rgb : to[best];
        }
    }

    private static final Map<ResourceLocation, Colours> COLOURS = new HashMap<>();
    /** The fusion whose animation is spawning particles right now (BedrockParticleKeyframeMixin). */
    private static Colours spawning;

    private FusionParticles() {
    }

    public static void remember(ResourceLocation texture, int[] before, int[] after) {
        Map<Long, Integer> counts = new HashMap<>();
        for (int i = 0; i < before.length; i++) {
            if (before[i] >>> 24 >= 128) {
                long pair = (long) (before[i] & 0xFFFFFF) << 24 | (after[i] & 0xFFFFFF);
                counts.merge(pair, 1, Integer::sum);
            }
        }
        List<Map.Entry<Long, Integer>> entries = new ArrayList<>(counts.entrySet());
        entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        int n = Math.min(MAX_PAIRS, entries.size());
        int[] from = new int[n];
        int[] to = new int[n];
        boolean changed = false;
        for (int i = 0; i < n; i++) {
            long pair = entries.get(i).getKey();
            from[i] = (int) (pair >>> 24) & 0xFFFFFF;
            to[i] = (int) pair & 0xFFFFFF;
            changed |= from[i] != to[i];
        }
        if (changed) {
            COLOURS.put(texture, new Colours(from, to, new HashMap<>()));
        }
    }

    /** How this fusion texture's colours changed, or null if they didn't (or it isn't a fusion texture). */
    public static Colours colours(ResourceLocation texture) {
        return COLOURS.get(texture);
    }

    /** A texture made from another (MissingNo.'s corrupted copy): its particles follow the same colours. */
    public static void sameColours(ResourceLocation texture, ResourceLocation source) {
        Colours colours = COLOURS.get(source);
        if (colours != null) {
            COLOURS.put(texture, colours);
        }
    }

    public static void forget(ResourceLocation texture) {
        COLOURS.remove(texture);
    }

    public static void clear() {
        COLOURS.clear();
    }

    /** BedrockParticleKeyframeMixin: an animation of this Pokémon starts (null when done) spawning particles. */
    public static void spawning(Entity entity) {
        spawning = null;
        if (entity instanceof PokemonEntity pokemon && pokemon.getDelegate() instanceof PosableState state) {
            // the same (cached) texture the fusion's body is drawn with
            ResourceLocation texture = FusionGraft.bodyTexture(
                    pokemon.getPokemon().getSpecies().getResourceIdentifier(), state);
            if (texture != null) {
                spawning = COLOURS.get(texture);
            }
        }
    }

    /** ParticleStormMixin: the colours for a particle effect being made now, or null. */
    public static Colours spawning() {
        return spawning;
    }

    /**
     * The tint to draw a particle with, from its grey picture: the colour it would have had (its picture's average
     * times its own tint), mapped to the fusion's colours, at the same brightness.
     */
    public static Vector4f tint(Colours colours, ResourceLocation sprite, Vector4f tint) {
        float[] average = GreyParticleSprites.average(sprite);
        if (average == null) {
            return tint;
        }
        float r = average[0] * tint.x;
        float g = average[1] * tint.y;
        float b = average[2] * tint.z;
        int rgb = Math.round(clamp(r) * 255) << 16 | Math.round(clamp(g) * 255) << 8 | Math.round(clamp(b) * 255);
        int target = colours.map(rgb);
        float tr = ((target >> 16) & 0xFF) / 255F;
        float tg = ((target >> 8) & 0xFF) / 255F;
        float tb = (target & 0xFF) / 255F;
        float targetMax = Math.max(tr, Math.max(tg, tb));
        if (targetMax <= 0) {
            return new Vector4f(0, 0, 0, tint.w);
        }
        // same brightness as before: the grey picture's own average brightness is average[3]
        float k = Math.max(r, Math.max(g, b)) / (targetMax * Math.max(0.05F, average[3]));
        return new Vector4f(clamp(tr * k), clamp(tg * k), clamp(tb * k), tint.w);
    }

    private static float clamp(float value) {
        return Math.max(0, Math.min(1, value));
    }

    private static double saturation(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        return max == 0 ? 0 : (max - min) / (double) max;
    }

    private static long distance(int a, int b) {
        long dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF);
        long dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF);
        long db = (a & 0xFF) - (b & 0xFF);
        return 2 * dr * dr + 4 * dg * dg + 3 * db * db;
    }
}
