/*
 * NIMM Chimera - the Chimera Ball. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.item;

import com.cobblemon.mod.common.api.pokeball.PokeBalls;
import com.cobblemon.mod.common.api.pokeball.catching.modifiers.MultiplierModifier;
import com.cobblemon.mod.common.item.PokeBallItem;
import com.cobblemon.mod.common.pokeball.PokeBall;
import de.nimmerland.chimera.Chimera;
import net.minecraft.resources.ResourceLocation;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

/**
 * The Chimera Ball: a Poke Ball in the Lab's look with one perk, a 3x catch rate on every Pokemon (an Ultra Ball is
 * 2x). It is a real Cobblemon ball (thrown, shaken, shown in the party and the summary like any other), registered in
 * Cobblemon's built-in ball list so caught Pokemon remember it.
 */
public final class ChimeraBall {

    public static final ResourceLocation ID = Chimera.id("chimera_ball");
    public static final float CATCH_RATE = 3.0F;
    private static PokeBall ball;

    private ChimeraBall() {
    }

    /** Called from item registration: the PokeBall and its item point at each other. */
    public static PokeBallItem createItem() {
        PokeBall pokeBall = new PokeBall(ID, new MultiplierModifier(CATCH_RATE, (thrower, pokemon) -> true), List.of(),
                0.8F, Chimera.id("chimera_ball"), Chimera.id("item/chimera_ball_model"), 1.25F, false);
        PokeBallItem item = new PokeBallItem(pokeBall);
        pokeBall.item = item;
        addToCobblemon(pokeBall);
        ball = pokeBall;
        return item;
    }

    public static PokeBall ball() {
        return ball;
    }

    @SuppressWarnings("unchecked")
    private static void addToCobblemon(PokeBall pokeBall) {
        try {
            Field defaults = PokeBalls.class.getDeclaredField("defaults");
            defaults.setAccessible(true);
            ((Map<ResourceLocation, PokeBall>) defaults.get(null)).put(ID, pokeBall);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Chimera.LOGGER.error("Chimera: couldn't add the Chimera Ball to Cobblemon's balls", e);
        }
    }
}
