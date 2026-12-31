/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera;

import de.nimmerland.chimera.platform.Platform;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;

import net.minecraft.resources.ResourceLocation;

import java.nio.file.Files;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import de.nimmerland.chimera.command.FusionCommands;
import de.nimmerland.chimera.fusion.FusionAspects;
import de.nimmerland.chimera.fusion.FusionDiscovery;
import de.nimmerland.chimera.fusion.FusionItemForms;
import de.nimmerland.chimera.fusion.FusionLevelUp;
import de.nimmerland.chimera.fusion.FusionStatProvider;
import de.nimmerland.chimera.fusion.FusionWorldAnimation;
import de.nimmerland.chimera.item.ModItems;
import de.nimmerland.chimera.network.ModNetworking;
import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokemon.aspect.AspectProvider;
import com.cobblemon.mod.common.api.pokemon.stats.StatProvider;

@Mod(Chimera.MOD_ID)
public class Chimera {
	public static final String MOD_ID = "nimm_chimera";

	// This logger is used to write text to the console and the log file.
	// It is considered best practice to use your mod id as the logger's name.
	// That way, it's clear which mod wrote info, warnings, and errors.
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public Chimera(IEventBus modBus) {
		// Opciones del servidor (config/fusionmon.json): antes de nada que calcule stats
		FusionConfig.load();
		de.nimmerland.chimera.fusion.FusionCorruption.configure(FusionConfig.corruptorSpecies());
		de.nimmerland.chimera.block.ModBlocks.initialize(modBus);
		ModItems.initialize(modBus);
		// Project Fusion switch-over (only does something when Project Fusion is not installed)
		de.nimmerland.chimera.compat.pf.PfMigration.initialize(modBus);
		de.nimmerland.chimera.economy.FusionPrice.load();
		FusionCommands.register();
		ModNetworking.initialize(modBus);
		// Envuelve la calculadora de stats de Cobblemon para que las fusiones usen sus propios stats base
		Cobblemon.INSTANCE.setStatProvider(new FusionStatProvider(Cobblemon.INSTANCE.getStatProvider()));
		// Al subir de nivel, la fusión también aprende los movimientos del cuerpo
		FusionLevelUp.register();
		// Formas por objeto equipado del cuerpo (placas, máscaras... de Mega Showdown)
		FusionItemForms.register();
		// Etiquetas (aspects) que dicen al cliente que un Pokémon es una fusión y quién es su cuerpo
		AspectProvider.Companion.register(new FusionAspects());
		// Registro de fusiones descubiertas de cada jugador (dato guardado con su partida)
		FusionDiscovery.initialize(modBus);
		// Fusión animada en el mundo cuando los dos Pokémon están fuera (avanza en cada tick del servidor)
		FusionWorldAnimation.initialize();
		// One look at each player's fusions after a server start (when they first join), nothing else
		de.nimmerland.chimera.fusion.FusionLoadCheck.initialize();
		// Nimmermore Soulbond for fusions (only if Nimmermore with the hook is installed)
		modBus.addListener(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent.class,
				event -> event.enqueueWork(de.nimmerland.chimera.compat.NimmermoreSoulbondCompat::register));
		// Create Aeronautics' Physics Assembler takes the whole Lab, not just the part it touches (only with Create)
		if (Platform.isModLoaded("create")) {
			modBus.addListener(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent.class,
					event -> event.enqueueWork(() -> de.nimmerland.chimera.compat.CreateCompat.register()));
		}

		NeoForge.EVENT_BUS.addListener(ServerStartingEvent.class, event -> checkStatProvider());
		// Species may change on /reload: the cached part forms are looked up again
		NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.OnDatapackSyncEvent.class,
				event -> de.nimmerland.chimera.fusion.FusionData.clearFormCache());
		// Enganches opcionales que no se han podido aplicar (ver MixinHealth): al log
		NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, event -> MixinHealth.check());

		LOGGER.info("NIMM Chimera loaded (engine based on Fusionmon, MPL-2.0)");
	}

	/**
	 * Otro mod puede cambiar la calculadora de stats de Cobblemon después de nosotros (un mod de stats, de dificultad...):
	 * la nuestra desaparecería y las fusiones pelearían con los stats de su cabeza, sin que nadie lo notase. Antes de
	 * arrancar el servidor se comprueba; si no es la nuestra, se envuelve la suya (las fusiones con nuestros stats, el
	 * resto con los del otro mod). Si el otro mod envolvió la nuestra, queda envuelta dos veces: no pasa nada.
	 */
	private static void checkStatProvider() {
		StatProvider current = Cobblemon.INSTANCE.getStatProvider();
		if (!(current instanceof FusionStatProvider)) {
			LOGGER.info("Chimera: otro mod ha cambiado la calculadora de stats de Cobblemon ({}); se envuelve para"
					+ " que las fusiones sigan con sus stats", current.getClass().getName());
			Cobblemon.INSTANCE.setStatProvider(new FusionStatProvider(current));
		}
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}

	/**
	 * Herramientas para grabar (/fusionmon spawn y forget en el servidor, para ops; /fusionviewer con renders en el
	 * cliente): en desarrollo (runClient/runServer), o con el jar publicado si "creatorTools": true en
	 * config/fusionmon.json (la forma documentada, para creadores de contenido y servidores; 0.1.3-beta). Siguen valiendo
	 * las de antes: el archivo config/fusionmon-devtools o el argumento de Java -Dfusionmon.devtools=true (CurseForge
	 * borra los argumentos al lanzar, por eso el archivo). Ningún jugador lo tiene sin ponerlo a mano: la gracia del mod
	 * es descubrir las fusiones jugando.
	 */
	public static boolean recordingTools() {
		return Platform.isDevelopmentEnvironment()
				|| FusionConfig.creatorTools()
				|| Boolean.getBoolean("fusionmon.devtools")
				|| Files.exists(Platform.configDir().resolve("fusionmon-devtools"));
	}
}
