/*
 * NIMM Chimera - MissingNo. glitch effects while a corrupted fusion is drawn. Licensed under the MIT license.
 */
package de.nimmerland.chimera.client;

import java.util.Map;
import java.util.Set;

import org.joml.Vector3f;

import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import de.nimmerland.chimera.fusion.FusionCorruption;
import net.minecraft.Util;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.particles.DustParticleOptions;

/**
 * Es (2026-12-26): MissingNo. corrupts the mon. Client only, and only while a corrupted fusion is being drawn (nothing
 * ticks, nothing runs for Pokémon off screen; a normal Pokémon costs one set lookup):
 * <ul>
 * <li>now and then one body part snaps a few pixels out of place for a moment, then back;</li>
 * <li>now and then the whole mon jumps sideways or stretches for a moment;</li>
 * <li>small glitch squares (purple, magenta, cyan, black, white dust) drift off it in the world.</li>
 * </ul>
 * Timing comes from the clock and the Pokémon's own hash, so each fusion glitches on its own beat.
 */
public final class FusionGlitch {

    private static final Vector3f[] COLOURS = {new Vector3f(0.42F, 0.12F, 0.69F), new Vector3f(0.97F, 0F, 0.97F),
            new Vector3f(0.19F, 0.94F, 0.97F), new Vector3f(0.02F, 0.02F, 0.03F), new Vector3f(0.91F, 0.91F, 0.91F)};

    private static ModelPart moved;
    private static float movedX;
    private static float movedY;
    private static float movedZ;

    private FusionGlitch() {
    }

    private static boolean corrupted(PosableState state) {
        if (state == null) {
            return false;
        }
        Set<String> aspects = state.getCurrentAspects();
        return aspects != null && aspects.contains(FusionCorruption.ASPECT);
    }

    /** A 0..1 hash of one 90 ms window of one Pokémon. */
    private static long window(int salt, int id) {
        long w = (Util.getMillis() + (id & 0xFFFF) * 37L) / 90;
        long h = (w * 0x9E3779B97F4A7C15L) ^ (id * 0xC2B2AE3D27D4EB4FL) ^ salt;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        return h ^ (h >>> 32);
    }

    /** Before a model is drawn (PosableModelMixin): maybe snap one part out of place for this frame. */
    public static void beforeModel(PosableModel model) {
        restore();
        PosableState state = model.getCurrentState();
        if (!corrupted(state)) {
            return;
        }
        long h = window(1, System.identityHashCode(state));
        if (Math.floorMod(h, 9) != 0) {
            return;
        }
        Map<String, ModelPart> parts = model.getRelevantPartsByName();
        if (parts.size() < 2) {
            return;
        }
        int pick = (int) Math.floorMod(h >>> 8, parts.size());
        for (ModelPart part : parts.values()) {
            if (pick-- == 0) {
                moved = part;
                movedX = part.x;
                movedY = part.y;
                movedZ = part.z;
                float d = 1.5F + Math.floorMod(h >>> 20, 3);
                part.x += (((h >>> 24) & 1) == 0 ? d : -d);
                part.y += (((h >>> 25) & 1) == 0 ? d : -d) * 0.6F;
                part.z += (((h >>> 26) & 1) == 0 ? d : -d) * 0.5F;
                break;
            }
        }
    }

    /** After the model was drawn: the part goes back. */
    public static void restore() {
        if (moved != null) {
            moved.x = movedX;
            moved.y = movedY;
            moved.z = movedZ;
            moved = null;
        }
    }

    /** While a Pokémon entity is drawn in the world (PokemonRendererMixin.scale): jumps and glitch squares. */
    public static void entity(PokemonEntity entity, PoseStack pose) {
        if (!entity.getAspects().contains(FusionCorruption.ASPECT)) {
            return;
        }
        long h = window(2, entity.getId());
        if (Math.floorMod(h, 14) == 0) {
            float side = (((h >>> 9) & 1) == 0 ? 1 : -1) * (0.04F + Math.floorMod(h >>> 12, 5) * 0.02F);
            pose.translate(side, 0, 0);
            if (((h >>> 15) & 3) == 0) {
                pose.scale(1.12F, 0.9F, 1.12F);
            }
        }
        // one glitch square about every 6 frames per fusion, only while it is drawn
        if (Math.floorMod(window(3, entity.getId()) ^ Util.getMillis(), 6) == 0) {
            var random = entity.getRandom();
            float w = entity.getBbWidth();
            float hh = entity.getBbHeight();
            entity.level().addParticle(new DustParticleOptions(COLOURS[random.nextInt(COLOURS.length)],
                            0.9F + random.nextFloat() * 0.8F),
                    entity.getX() + (random.nextDouble() - 0.5) * w * 1.6,
                    entity.getY() + random.nextDouble() * hh * 1.1,
                    entity.getZ() + (random.nextDouble() - 0.5) * w * 1.6, 0, 0.02, 0);
        }
    }
}
