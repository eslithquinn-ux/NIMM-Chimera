/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.client.texture;

import de.nimmerland.chimera.Chimera;
import com.cobblemon.mod.common.client.render.VaryingRenderableResolver;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * Texturas de las fusiones, generadas en memoria la primera vez que se pintan (solo cliente, hilo de render).
 *
 * Modo normal: el Pokémon visible es la cabeza y Cobblemon ya ha elegido su textura (con su shiny, sexo...).
 * Aquí le cambiamos los colores por los de la textura del cuerpo (ver FusionPalette), que sacamos del
 * resolver del cuerpo con sus propios aspects (ver FusionBody).
 * Prototipo cabeza sobre cuerpo (FusionGraft): al revés, el cuerpo se pinta con los colores de la cabeza.
 */
public final class FusionTextures {

    private static final String GENERATED_PREFIX = "fusion_textures/";

    /**
     * Texturas generadas que se guardan como mucho. Cada una ocupa 64 KB (128x128) o 256 KB (256x256): sin límite, al
     * recorrer cientos de fusiones en el visor (FusionDexScreen) la memoria no paraba de crecer. Las que se están
     * pintando se piden en cada fotograma, así que nunca son las más viejas; una liberada se vuelve a generar si hace
     * falta (milisegundos).
     */
    private static final int MAX_GENERATED = 256;

    /** "textura de cabeza|especie del cuerpo|aspects del cuerpo" → textura a usar (ahorra preguntar al resolver). */
    private static final Map<String, ResourceLocation> FUSIONS = new HashMap<>();
    /**
     * "textura|textura de la paleta" → textura recoloreada (o la original si falló). En orden de uso (la más reciente,
     * al final): al pasar de MAX_GENERATED se libera la que lleva más tiempo sin usarse.
     */
    private static final Map<String, ResourceLocation> RECOLORED = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ResourceLocation> eldest) {
            if (size() <= MAX_GENERATED) {
                return false;
            }
            ResourceLocation texture = eldest.getValue();
            if (GENERATED.remove(texture)) {
                Minecraft.getInstance().getTextureManager().release(texture);
                de.nimmerland.chimera.client.FusionParticles.forget(texture);
                // Lo que apuntaba a ella tiene que volver a pedirla
                FUSIONS.values().removeIf(texture::equals);
            }
            return true;
        }
    };
    private static final Set<ResourceLocation> GENERATED = new HashSet<>();
    private static int nextId;
    private static boolean roleColours = true;

    /** Chimera Fusions colour by role (RolePalette). Off only for comparisons (test probes). */
    public static boolean roleColours() {
        return roleColours;
    }

    public static void setRoleColours(boolean value) {
        if (roleColours != value) {
            roleColours = value;
            clear();
        }
    }

    private FusionTextures() {
    }

    /**
     * La textura con la que pintar un Pokémon: la original si no es una fusión.
     * Se llama en cada fotograma, así que lo normal es que salga de la caché.
     */
    public static ResourceLocation textureFor(ResourceLocation headTexture, Set<String> aspects) {
        if (headTexture == null) {
            return null;
        }
        FusionBody body = FusionBody.of(aspects);
        if (body == null) {
            return headTexture;
        }

        String key = headTexture + "|" + body.species() + "|" + body.aspects();
        ResourceLocation cached = FUSIONS.get(key);
        if (cached != null) {
            return cached;
        }

        ResourceLocation result = headTexture;
        VaryingRenderableResolver bodyResolver = body.resolver();
        if (bodyResolver != null) {
            try {
                // La textura que tendría el cuerpo, preguntando a su resolver con sus aspects
                result = recolored(headTexture, bodyResolver.getTexture(body.state()));
            } catch (RuntimeException e) {
                // Un resolver mal definido (p. ej. de un resource pack) no debe tumbar el juego: colores de la cabeza
                Chimera.LOGGER.warn("No se pudo pedir la textura del cuerpo de la fusión {}", key, e);
            }
        }
        FUSIONS.put(key, result);
        return result;
    }

    /** La textura "target" pintada con los colores de "palette" (o target tal cual si no se pudo generar). */
    public static ResourceLocation recolored(ResourceLocation target, ResourceLocation palette) {
        return recolored(target, palette, false);
    }

    /** Chimera: with byRole, colours swap by role (RolePalette, the Darkzor look) instead of by brightness. */
    public static ResourceLocation recolored(ResourceLocation target, ResourceLocation palette, boolean byRole) {
        String key = (byRole ? "role|" : "") + target + "|" + palette;
        ResourceLocation cached = RECOLORED.get(key);
        if (cached != null) {
            return cached;
        }

        ResourceLocation result = target;
        try {
            result = generate(target, palette, (targetColours, paletteColours) -> byRole
                    ? RolePalette.recolor(targetColours.pixels(), paletteColours.pixels())
                    : FusionPalette.recolor(targetColours.pixels(), paletteColours.pixels()));
        } catch (Exception e) {
            // Mejor una fusión con sus colores originales que un crash al pintar
            Chimera.LOGGER.warn("No se pudo generar la textura de fusión {}", key, e);
        }
        // También se guarda el fallo: así no se reintenta (y se avisa) en cada fotograma
        RECOLORED.put(key, result);
        return result;
    }

    /**
     * Base Fusion (Es, 2026-12-28: "exactly how Project Fusion worked"): the body's texture with whole areas in the
     * head's colours (BasePalette). The models say which pixels are really seen (ModelTexels). Made once, cached.
     */
    public static ResourceLocation baseFusion(ResourceLocation body, Supplier<PosableModel> bodyModel,
                                              ResourceLocation head, Supplier<PosableModel> headModel) {
        BaseKey baseKey = new BaseKey(body, head);
        String key = BASE_KEYS.computeIfAbsent(baseKey, k -> "base|" + k.body() + "|" + k.head());
        ResourceLocation cached = RECOLORED.get(key);
        if (cached != null) {
            return cached;
        }
        ResourceLocation result = body;
        try {
            result = generate(body, head, (bodyColours, headColours) -> BasePalette.recolor(
                    bodyColours.pixels(), bodyColours.use(bodyModel), headColours.pixels(), headColours.use(headModel)));
        } catch (Exception e) {
            Chimera.LOGGER.warn("Chimera: couldn't make the Base Fusion texture {}", key, e);
        }
        RECOLORED.put(key, result);
        return result;
    }

    private record BaseKey(ResourceLocation body, ResourceLocation head) {
    }

    /** The cache keys of Base Fusions, so drawing one makes no new strings. */
    private static final Map<BaseKey, String> BASE_KEYS = new HashMap<>();

    /**
     * Chimera: the texture corrupted by MissingNo. (see CorruptedPixels), made once per texture and seed and cached
     * with the other generated textures. The original if anything fails.
     */
    public static ResourceLocation corrupted(ResourceLocation texture, long seed) {
        if (texture == null) {
            return null;
        }
        String key = "corrupt|" + texture + "|" + seed;
        ResourceLocation cached = RECOLORED.get(key);
        if (cached != null) {
            return cached;
        }
        ResourceLocation result = texture;
        try {
            NativeImage source = null;
            boolean owned = false;
            if (GENERATED.contains(texture)
                    && Minecraft.getInstance().getTextureManager().getTexture(texture) instanceof DynamicTexture dynamic) {
                source = dynamic.getPixels();
            } else {
                source = read(Minecraft.getInstance().getResourceManager(), texture);
                owned = true;
            }
            try {
                if (source != null) {
                    int width = source.getWidth();
                    int height = source.getHeight();
                    int[] argb = pixels(source);
                    CorruptedPixels.corrupt(argb, width, height, seed);
                    NativeImage image = new NativeImage(width, height, false);
                    for (int y = 0; y < height; y++) {
                        for (int x = 0; x < width; x++) {
                            image.setPixelRGBA(x, y, toAbgr(argb[y * width + x]));
                        }
                    }
                    ResourceLocation id = Chimera.id(GENERATED_PREFIX + nextId++);
                    Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
                    GENERATED.add(id);
                    de.nimmerland.chimera.client.FusionParticles.sameColours(id, texture);
                    result = id;
                }
            } finally {
                if (owned && source != null) {
                    source.close();
                }
            }
        } catch (Exception e) {
            Chimera.LOGGER.warn("Couldn't corrupt the fusion texture {}", key, e);
        }
        RECOLORED.put(key, result);
        return result;
    }

    /** The corrupted texture for a fusion with these aspects, or the texture as it is. */
    public static ResourceLocation corruptedFor(ResourceLocation texture, Set<String> aspects) {
        if (texture == null || aspects == null || !aspects.contains(de.nimmerland.chimera.fusion.FusionCorruption.ASPECT)) {
            return texture;
        }
        de.nimmerland.chimera.genetics.ChimeraGenome genome =
                de.nimmerland.chimera.genetics.ChimeraGenome.fromAspects(aspects);
        return corrupted(texture, genome != null ? genome.seed() : 0x4D4E);
    }

    /**
     * A layer of a fusion's body (Charizard's tail flame, Magcargo's glowing lava, eyes that glow...) repainted the
     * way the body's colours changed (Es: flames take the fusion's colours). Made once per layer picture and fusion
     * texture, then cached; the texture as it is if the body's colours didn't change.
     */
    public static ResourceLocation layerFor(ResourceLocation layer, ResourceLocation bodyTexture) {
        if (layer == null || bodyTexture == null) {
            return layer;
        }
        de.nimmerland.chimera.client.FusionParticles.Colours colours =
                de.nimmerland.chimera.client.FusionParticles.colours(bodyTexture);
        if (colours == null) {
            return layer;
        }
        LayerKey key = new LayerKey(layer, bodyTexture);
        ResourceLocation cached = LAYER_TEXTURES.get(key);
        if (cached != null) {
            return cached;
        }
        if (LAYER_TEXTURES.size() >= MAX_GENERATED) {
            for (ResourceLocation old : LAYER_TEXTURES.values()) {
                if (GENERATED.remove(old)) {
                    Minecraft.getInstance().getTextureManager().release(old);
                }
            }
            LAYER_TEXTURES.clear();
        }
        ResourceLocation result = layer;
        try (NativeImage source = read(Minecraft.getInstance().getResourceManager(), layer)) {
            int width = source.getWidth();
            int height = source.getHeight();
            NativeImage image = new NativeImage(width, height, false);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int argb = toAbgr(source.getPixelRGBA(x, y));
                    image.setPixelRGBA(x, y, toAbgr(argb >>> 24 == 0 ? argb
                            : (argb & 0xFF000000) | colours.mapKeepingBrightness(argb & 0xFFFFFF)));
                }
            }
            ResourceLocation id = Chimera.id(GENERATED_PREFIX + nextId++);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
            GENERATED.add(id);
            result = id;
        } catch (IOException | RuntimeException e) {
            Chimera.LOGGER.warn("Chimera: couldn't repaint the layer {} of a fusion: {}", layer, e.toString());
        }
        LAYER_TEXTURES.put(key, result);
        return result;
    }

    private record LayerKey(ResourceLocation layer, ResourceLocation body) {
    }

    /** Repainted layers (layerFor); a record key, so drawing a cached layer makes no new strings. */
    private static final Map<LayerKey, ResourceLocation> LAYER_TEXTURES = new HashMap<>();

    public static boolean isGenerated(ResourceLocation texture) {
        return GENERATED.contains(texture);
    }

    /** Al recargar recursos (F3+T, cambiar de resource pack) las texturas de base pueden haber cambiado. */
    public static void clear() {
        for (ResourceLocation texture : GENERATED) {
            Minecraft.getInstance().getTextureManager().release(texture);
        }
        GENERATED.clear();
        LAYER_TEXTURES.clear();
        de.nimmerland.chimera.client.FusionParticles.clear();
        FUSIONS.clear();
        RECOLORED.clear();
        BASE_KEYS.clear();
    }

    private static ResourceLocation generate(ResourceLocation target, ResourceLocation palette,
                                             BiFunction<PictureColours, PictureColours, int[]> recolour)
            throws IOException {
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        try (NativeImage targetImage = read(resources, target); NativeImage paletteImage = read(resources, palette)) {
            PictureColours before = PictureColours.of(resources, target, targetImage, pixels(targetImage));
            int[] after = recolour.apply(before, PictureColours.of(resources, palette, paletteImage, pixels(paletteImage)));
            int[] recolored = before.paint(pixels(targetImage), after);

            // La imagen pasa a ser de la DynamicTexture, que la libera al liberar la textura (no va en el try)
            int width = targetImage.getWidth();
            NativeImage image = new NativeImage(width, targetImage.getHeight(), false);
            for (int y = 0; y < targetImage.getHeight(); y++) {
                for (int x = 0; x < width; x++) {
                    image.setPixelRGBA(x, y, toAbgr(recolored[y * width + x]));
                }
            }

            ResourceLocation id = Chimera.id(GENERATED_PREFIX + nextId++);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
            GENERATED.add(id);
            // Es: particles and flames of a fusion take its colours; remember how this texture's colours changed
            de.nimmerland.chimera.client.FusionParticles.remember(id, before.pixels(), after);
            return id;
        }
    }

    private static NativeImage read(ResourceManager resources, ResourceLocation texture) throws IOException {
        try (InputStream stream = resources.open(texture)) {
            return NativeImage.read(stream);
        }
    }

    /** NativeImage guarda los píxeles como 0xAABBGGRR; FusionPalette trabaja en 0xAARRGGBB. */
    private static int[] pixels(NativeImage image) {
        int[] pixels = new int[image.getWidth() * image.getHeight()];
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                pixels[y * image.getWidth() + x] = toAbgr(image.getPixelRGBA(x, y));
            }
        }
        return pixels;
    }

    /** Intercambia rojo y azul: sirve en los dos sentidos (ABGR ↔ ARGB). */
    private static int toAbgr(int color) {
        return (color & 0xFF00FF00) | ((color >> 16) & 0xFF) | ((color & 0xFF) << 16);
    }
}
