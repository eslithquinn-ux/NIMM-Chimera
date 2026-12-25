/*
 * NIMM Chimera - Nimmermore Soulbond hook. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.compat;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import de.nimmerland.chimera.Chimera;
import de.nimmerland.chimera.fusion.FusionSoulbond;
import de.nimmerland.chimera.platform.Platform;
import net.minecraft.core.RegistryAccess;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Registers Chimera with Nimmermore's Soulbond (dev.nimmermore.SoulbondProvider) without compiling against it, so
 * Chimera runs fine without Nimmermore. Nimmermore keeps friendship, button, effect and timing; Chimera only says
 * which fusions can transform and changes the right part (FusionSoulbond).
 */
public final class NimmermoreSoulbondCompat {

    private static final String PROVIDER = "dev.nimmermore.SoulbondProvider";
    private static final String SOULBOND = "dev.nimmermore.Soulbond";

    private NimmermoreSoulbondCompat() {
    }

    /** At common setup (client and server). */
    public static void register() {
        if (!Platform.isModLoaded("nimmermore")) {
            return;
        }
        try {
            Class<?> provider = Class.forName(PROVIDER);
            Object proxy = Proxy.newProxyInstance(NimmermoreSoulbondCompat.class.getClassLoader(),
                    new Class<?>[]{provider}, (self, method, args) -> invoke(self, method, args));
            Method register = Class.forName(SOULBOND).getMethod("register", provider);
            register.invoke(null, proxy);
            Chimera.LOGGER.info("Chimera: fusions can Soulbond (Nimmermore hook registered)");
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            // An older Nimmermore without the hook: fusions just can't Soulbond
            Chimera.LOGGER.info("Chimera: this Nimmermore has no Soulbond hook, fusions can't Soulbond");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Chimera.LOGGER.warn("Chimera: couldn't register the Soulbond hook", e);
        }
    }

    private static Object invoke(Object self, Method method, Object[] args) {
        switch (method.getName()) {
            case "hashCode":
                return System.identityHashCode(self);
            case "equals":
                return self == args[0];
            case "toString":
                return "ChimeraSoulbondProvider";
            default:
                break;
        }
        try {
            return switch (method.getName()) {
                case "showdownForm" -> FusionSoulbond.showdownForm((Pokemon) args[0]);
                case "isAwakened" -> FusionSoulbond.isAwakened((Pokemon) args[0]);
                case "showsAwakened" -> FusionSoulbond.isAwakened(((PokemonEntity) args[0]).getPokemon());
                case "apply" -> FusionSoulbond.apply((Pokemon) args[0], registryAccess());
                case "revert" -> FusionSoulbond.revert((Pokemon) args[0]);
                default -> method.getReturnType() == boolean.class ? Boolean.FALSE : null;
            };
        } catch (RuntimeException e) {
            // Never break Nimmermore over a fusion: "not mine" / "didn't change"
            Chimera.LOGGER.warn("Chimera: Soulbond hook failed in {}", method.getName(), e);
            return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
        }
    }

    private static RegistryAccess registryAccess() {
        return ServerLifecycleHooks.getCurrentServer().registryAccess();
    }
}
