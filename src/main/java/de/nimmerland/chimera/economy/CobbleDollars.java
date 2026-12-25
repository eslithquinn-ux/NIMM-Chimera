/*
 * NIMM Chimera - CobbleDollars bridge. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.economy;

import de.nimmerland.chimera.Chimera;
import de.nimmerland.chimera.platform.Platform;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Method;
import java.math.BigInteger;

/**
 * Poké dollars through CobbleDollars, without compiling against it (reflection on its public player extension
 * functions). Server side only. Without CobbleDollars, fusions are free.
 */
public final class CobbleDollars {

    private static final String EXTENSIONS = "fr.harmex.cobbledollars.common.utils.extensions.PlayerExtensionKt";
    private static Method get;
    private static Method set;
    private static boolean looked;

    private CobbleDollars() {
    }

    public static boolean available() {
        lookUp();
        return get != null && set != null;
    }

    private static synchronized void lookUp() {
        if (looked) {
            return;
        }
        looked = true;
        if (!Platform.isModLoaded("cobbledollars")) {
            return;
        }
        try {
            Class<?> extensions = Class.forName(EXTENSIONS);
            get = extensions.getMethod("getCobbleDollars", Player.class);
            set = extensions.getMethod("setCobbleDollars", Player.class, BigInteger.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            get = null;
            set = null;
            Chimera.LOGGER.warn("Chimera: CobbleDollars found but its API changed; fusions are free until fixed", e);
        }
    }

    public static long balance(Player player) {
        if (!available()) {
            return Long.MAX_VALUE;
        }
        try {
            BigInteger value = (BigInteger) get.invoke(null, player);
            return value.bitLength() > 62 ? Long.MAX_VALUE : value.longValue();
        } catch (ReflectiveOperationException | RuntimeException e) {
            Chimera.LOGGER.warn("Chimera: couldn't read CobbleDollars", e);
            return 0;
        }
    }

    /** Takes the price in one step on the server thread. False (nothing taken) if the player can't pay. */
    public static boolean charge(Player player, long price) {
        if (price <= 0 || player.getAbilities().instabuild || !available()) {
            return true;
        }
        try {
            BigInteger balance = (BigInteger) get.invoke(null, player);
            BigInteger cost = BigInteger.valueOf(price);
            if (balance.compareTo(cost) < 0) {
                return false;
            }
            set.invoke(null, player, balance.subtract(cost));
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            Chimera.LOGGER.warn("Chimera: couldn't charge CobbleDollars", e);
            return false;
        }
    }

    /** Gives money back (a fusion that failed after paying). */
    public static void refund(Player player, long price) {
        if (price <= 0 || player.getAbilities().instabuild || !available()) {
            return;
        }
        try {
            BigInteger balance = (BigInteger) get.invoke(null, player);
            set.invoke(null, player, balance.add(BigInteger.valueOf(price)));
        } catch (ReflectiveOperationException | RuntimeException e) {
            Chimera.LOGGER.error("Chimera: couldn't refund {} CobbleDollars to {}", price,
                    player.getName().getString(), e);
        }
    }
}
