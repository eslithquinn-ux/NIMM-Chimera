/*
 * NIMM Chimera - how much of a Pokémon each colour of its picture covers. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.texture;

import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.mojang.blaze3d.platform.NativeImage;
import de.nimmerland.chimera.Chimera;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The palettes choose a fusion's colours by how much of the picture and the model each colour fills. Nimmermore packs
 * the pictures of its Pokémon tightly for weak PCs: every different piece is in them only once. That would give fusions
 * other colours than before, so it puts the numbers of the original picture beside the packed one
 * ({@code <picture>.png.colours}, one line per colour: ARGB, faces that show it, pixels). Any other picture is counted
 * as it is.
 *
 * Read once per generated texture, never per frame.
 *
 * @param pixels the pixels to count (ARGB); for a packed picture those of the original, sorted by colour
 * @param faces  how many faces show each of them, or null if the model has to be asked (ModelTexels)
 */
record PictureColours(int[] pixels, float[] faces, int width, int height) {

    static PictureColours of(ResourceManager resources, ResourceLocation picture, NativeImage image, int[] pixels) {
        var original = resources.getResource(picture.withSuffix(".colours"));
        // a resource pack with its own version of the picture has no numbers for it
        if (original.isPresent() && resources.getResource(picture).map(found -> found.sourcePackId())
                .filter(original.get().sourcePackId()::equals).isPresent()) {
            try (BufferedReader reader = original.get().openAsReader()) {
                int[] colours = new int[1024];
                float[] faces = new float[1024];
                int size = 0;
                for (String line; (line = reader.readLine()) != null; ) {
                    String[] parts = line.split(" ");
                    int end = size + Integer.parseInt(parts[2]);
                    if (end > colours.length) {
                        colours = Arrays.copyOf(colours, Math.max(end, 2 * colours.length));
                        faces = Arrays.copyOf(faces, colours.length);
                    }
                    Arrays.fill(colours, size, end, Integer.parseUnsignedInt(parts[0], 16));
                    Arrays.fill(faces, size, end, Integer.parseInt(parts[1]));
                    size = end;
                }
                return new PictureColours(Arrays.copyOf(colours, size), Arrays.copyOf(faces, size), 0, 0);
            } catch (IOException | RuntimeException e) {
                Chimera.LOGGER.warn("Chimera: couldn't read the colours of {}: {}", picture, e.toString());
            }
        }
        return new PictureColours(pixels, null, image.getWidth(), image.getHeight());
    }

    /** How many faces show each pixel, or null if unknown. */
    float[] use(Supplier<PosableModel> model) {
        return width == 0 ? faces : ModelTexels.of(model.get(), width, height);
    }

    /** The picture with its colours changed the way these pixels changed. */
    int[] paint(int[] picture, int[] after) {
        if (width != 0) {
            return after;
        }
        Map<Integer, Integer> changes = new HashMap<>();
        for (int i = 0; i < pixels.length; i++) {
            changes.put(pixels[i] & 0xFFFFFF, after[i] & 0xFFFFFF);
        }
        int[] painted = picture.clone();
        for (int i = 0; i < painted.length; i++) {
            Integer rgb = changes.get(painted[i] & 0xFFFFFF);
            if (rgb != null && painted[i] >>> 24 != 0) {
                painted[i] = painted[i] & 0xFF000000 | rgb;
            }
        }
        return painted;
    }
}
