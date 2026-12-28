/*
 * NIMM Chimera - one check per player's fusions after a server start. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.fusion;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import de.nimmerland.chimera.genetics.ChimeraOptions;
import de.nimmerland.chimera.genetics.FusionMode;
import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.storage.pc.PCStore;
import com.cobblemon.mod.common.pokemon.Pokemon;
import de.nimmerland.chimera.Chimera;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;

/**
 * Es (2026-12-25): check fusions only when something happens, plus once after a server restart to fix broken ones;
 * nothing while nothing happens.
 *
 * After a start, the first time a player joins (that is when Cobblemon loads their party and PCs anyway), each of
 * their fusions is looked at once:
 * <ul>
 * <li>a part from a mod that is no longer installed is reported in the server log only (Es: players get no message,
 * they can't fix it); the fusion is kept
 * as it is, so it works again once the mod is back;</li>
 * <li>the fusion's aspects are worked out again, so clients see it right after an update of Chimera;</li>
 * <li>a Base Fusion from before 0.10.0 gets the shiny or alpha look and the IVs and EVs of its body back
 * (BaseFusion.improveOld, once per fusion);</li>
 * <li>its remembered answers (FusionFacts) start fresh.</li>
 * </ul>
 * Normal Pokémon cost one map lookup each. After that, nothing until the next restart: no timers, no ticking.
 */
public final class FusionLoadCheck {

    private static final Set<UUID> CHECKED = new HashSet<>();

    private FusionLoadCheck() {
    }

    public static void initialize() {
        NeoForge.EVENT_BUS.addListener(ServerStartingEvent.class, event -> CHECKED.clear());
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> {
            Player entity = event.getEntity();
            if (entity instanceof ServerPlayer player && CHECKED.add(player.getUUID())) {
                check(player);
            }
        });
    }

    private static void check(ServerPlayer player) {
        int fusions = 0;
        int broken = 0;
        int improved = 0;
        try {
            List<Pokemon> all = new ArrayList<>();
            Cobblemon.INSTANCE.getStorage().getParty(player).forEach(all::add);
            for (PCStore pc : Cobblemon.INSTANCE.getStorage().getPCs(player.getUUID(), player.registryAccess())) {
                pc.forEach(all::add);
            }
            for (Pokemon pokemon : all) {
                if (pokemon == null || !FusionData.isFusion(pokemon)) {
                    continue;
                }
                fusions++;
                String missing = FusionData.missingSpecies(pokemon);
                if (missing != null) {
                    broken++;
                    Chimera.LOGGER.warn("Chimera: {}'s fusion {} contains {}, which isn't installed",
                            player.getName().getString(), pokemon.getUuid(), missing);
                    continue;
                }
                try {
                    if (ChimeraOptions.mode(pokemon) == FusionMode.BASE && !BaseFusion.followsBody(pokemon)
                            && BaseFusion.improveOld(pokemon, FusionData.readHead(pokemon, player.registryAccess()),
                            FusionData.readBody(pokemon, player.registryAccess()))) {
                        improved++;
                    }
                    pokemon.updateAspects();
                } catch (RuntimeException e) {
                    broken++;
                    Chimera.LOGGER.warn("Chimera: couldn't refresh {}'s fusion {}", player.getName().getString(),
                            pokemon.getUuid(), e);
                }
            }
        } catch (RuntimeException e) {
            Chimera.LOGGER.error("Chimera: fusion check failed for {}", player.getName().getString(), e);
        }
        if (fusions > 0) {
            Chimera.LOGGER.info("Chimera: checked {} fusion(s) of {} after the server start, {} improved, {} with problems",
                    fusions, player.getName().getString(), improved, broken);
        }
    }
}
