/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.client;

import de.nimmerland.chimera.Chimera;
import de.nimmerland.chimera.MixinHealth;
import de.nimmerland.chimera.client.model.FusionGraft;
import de.nimmerland.chimera.client.screen.FusionAlbumScreen;
import de.nimmerland.chimera.client.screen.FusionAnimationScreen;
import de.nimmerland.chimera.client.screen.FusionConfirmScreen;
import de.nimmerland.chimera.client.screen.FusionDexScreen;
import de.nimmerland.chimera.client.screen.SpeciesInspectorScreen;
import de.nimmerland.chimera.client.screen.UnfuseConfirmScreen;
import de.nimmerland.chimera.client.texture.FusionTextures;
import de.nimmerland.chimera.network.FusionResultPayload;
import de.nimmerland.chimera.network.FusionRulesPayload;
import de.nimmerland.chimera.network.OpenFusionAlbumPayload;
import de.nimmerland.chimera.network.OpenFusionScreenPayload;
import de.nimmerland.chimera.network.OpenStationPayload;
import de.nimmerland.chimera.network.StationPreviewPayload;
import de.nimmerland.chimera.client.screen.FusionStationScreen;
import de.nimmerland.chimera.network.OpenUnfuseScreenPayload;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import de.nimmerland.chimera.network.ModNetworking;
import de.nimmerland.chimera.platform.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** NeoForge port: client entrypoint (only constructed on the physical client). */
@Mod(value = Chimera.MOD_ID, dist = Dist.CLIENT)
public class ChimeraClient {

	private static void feedback(CommandSourceStack source, Component message) {
		source.sendSuccess(() -> message, false);
	}

	public ChimeraClient(IEventBus modBus) {
		// Grey copies of particle pictures, so fusion particles can take the fusion's colours (FusionParticles)
		modBus.addListener(net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent.class,
				event -> de.nimmerland.chimera.client.texture.GreyParticleSprites.type = event.register(
						de.nimmerland.chimera.Chimera.id("grey_particles"),
						de.nimmerland.chimera.client.texture.GreyParticleSprites.CODEC));
		// El servidor pide abrir una pantalla (NeoForge ejecuta los receptores en el hilo del cliente)
		ModNetworking.clientHandlers = new ModNetworking.ClientHandlers() {
			@Override
			public void openFusionScreen(OpenFusionScreenPayload payload) {
				Minecraft.getInstance().setScreen(new FusionConfirmScreen(payload));
			}

			@Override
			public void openUnfuseScreen(OpenUnfuseScreenPayload payload) {
				Minecraft.getInstance().setScreen(new UnfuseConfirmScreen(payload));
			}

			@Override
			public void openFusionAlbum(OpenFusionAlbumPayload payload) {
				// El Fusion Album del jugador (Shift + clic con el inyector, o /fusionalbum)
				Minecraft.getInstance().setScreen(new FusionAlbumScreen(payload.discovered()));
			}

			@Override
			public void fusionResult(FusionResultPayload payload) {
				// La fusión aceptada ya está hecha: animación de pantalla, o ninguna si se ve en el mundo
				FusionAnimationScreen.onResult(Minecraft.getInstance(), payload.inWorld());
			}

			@Override
			public void openStation(OpenStationPayload payload) {
				Minecraft client = Minecraft.getInstance();
				if (client.screen instanceof FusionStationScreen station) {
					station.accept(payload);
				} else if (client.screen instanceof FusionAnimationScreen animation
						&& animation.returnTo() instanceof FusionStationScreen station) {
					// separating: the split animation is showing, the Lab screen behind it gets the new party
					station.accept(payload);
				} else if (!payload.refresh()) {
					client.setScreen(new FusionStationScreen(payload));
				}
			}

			@Override
			public void labFx(de.nimmerland.chimera.network.LabFxPayload payload) {
				LabRenderer.play(payload);
			}

			@Override
			public void stationPreview(StationPreviewPayload payload) {
				if (Minecraft.getInstance().screen instanceof FusionStationScreen station) {
					station.acceptPreview(payload);
				}
			}

			@Override
			public void rules(FusionRulesPayload payload) {
				// Opciones del servidor (bonus de stats): al entrar; al salir se olvidan
				ServerRules.set(payload.statBonusPercent(), payload.forceColorsMode(), payload.chaosStatBonusPercent());
			}
		};
		ServerRules.init();
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> {
			ServerRules.reset();
			de.nimmerland.chimera.fusion.FusionData.clearFormCache();
		});
		// "Fusion" in the tooltip: EMI/JEI search tooltips, so typing "fusion" finds the Lab, injector and ball
		NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class, event -> {
			net.minecraft.world.item.ItemStack stack = event.getItemStack();
			if (stack.is(de.nimmerland.chimera.item.ModItems.FUSION_INJECTOR.get())) {
				event.getToolTip().add(net.minecraft.network.chat.Component.translatable(
						"item.nimm_chimera.fusion_injector.tooltip").withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
				event.getToolTip().add(net.minecraft.network.chat.Component.translatable(
						"item.nimm_chimera.fusion_injector.tooltip2").withStyle(net.minecraft.ChatFormatting.GRAY));
			} else if (stack.is(de.nimmerland.chimera.item.ModItems.CHIMERA_BALL.get())) {
				event.getToolTip().add(net.minecraft.network.chat.Component.translatable(
						"item.nimm_chimera.chimera_ball.tooltip").withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
			}
		});
		// Enganches de cliente que no se han podido aplicar (ver MixinHealth): al log, al arrancar y al entrar en un
		// mundo (algunas clases de Cobblemon se cargan solo entonces)
		modBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(MixinHealth::check));
		// Chimera Lab: crystal, rings and the fusion animation (client only, only while on screen)
		modBus.addListener(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers.class, event ->
				event.registerBlockEntityRenderer(de.nimmerland.chimera.block.ModBlocks.CHIMERA_LAB_ENTITY.get(),
						LabRenderer::new));
		modBus.addListener(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional.class, event -> {
			event.register(LabRenderer.CRYSTAL);
			event.register(LabRenderer.RING_OUTER);
			event.register(LabRenderer.RING_INNER);
			event.register(LabRenderer.RING_GLOW);
		});
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingIn.class, event -> MixinHealth.check());

		// Herramientas para afinar los visuales (ajustes finos de /fusionvisual, /fusioninspect): solo en desarrollo
		// (runClient); el inspector lee archivos que solo hay en el proyecto. /fusionviewer, también con creatorTools: el
		// visor enseña todas las fusiones sin jugar (la gracia es capturar, probar y ver qué sale), así que solo lo tiene
		// quien lo activa a mano
		boolean dev = Platform.isDevelopmentEnvironment();

		// /fusionvisual colors|graft: elige cómo se ven las fusiones en este cliente (graft = cabeza sobre cuerpo, ver
		// FusionGraft; colors = la cabeza con los colores del cuerpo), por si alguna sale rara o va lenta.
		// Es un comando de cliente: no pasa por el servidor ni necesita trucos.
		NeoForge.EVENT_BUS.addListener(RegisterClientCommandsEvent.class, event -> {
			var dispatcher = event.getDispatcher();
			LiteralArgumentBuilder<CommandSourceStack> visual = Commands.literal("fusionvisual")
					.then(Commands.literal("colors").executes(context -> {
						FusionGraft.setEnabled(false);
						feedback(context.getSource(), Component.translatable("command.fusionmon.visual.colors"));
						return 1;
					}))
					.then(Commands.literal("graft").executes(context -> {
						FusionGraft.setEnabled(true);
						// Con el modo colores forzado (config/fusionmon.json del juego o del servidor) no cambia nada
						feedback(context.getSource(), Component.translatable(FusionGraft.isForcedColors()
								? "command.fusionmon.visual.forced" : "command.fusionmon.visual.graft"));
						return 1;
					}));
			if (dev) {
				// /fusionvisual tail|decor|top on|off, align pivot|skull|base: para comparar reglas del graft
				visual.then(Commands.literal("tail")
								.then(Commands.literal("on").executes(context -> {
									FusionGraft.setTails(true);
									feedback(context.getSource(), Component.translatable("command.fusionmon.visual.tail.on"));
									return 1;
								}))
								.then(Commands.literal("off").executes(context -> {
									FusionGraft.setTails(false);
									feedback(context.getSource(), Component.translatable("command.fusionmon.visual.tail.off"));
									return 1;
								})))
						.then(Commands.literal("decor")
								.then(Commands.literal("on").executes(context -> {
									FusionGraft.setDecorations(true);
									feedback(context.getSource(), Component.translatable("command.fusionmon.visual.decor.on"));
									return 1;
								}))
								.then(Commands.literal("off").executes(context -> {
									FusionGraft.setDecorations(false);
									feedback(context.getSource(), Component.translatable("command.fusionmon.visual.decor.off"));
									return 1;
								})))
						// /fusionvisual top on|off: cuerpos sin cabeza (Voltorb, Lunatone...) con los complementos de la cabeza o en
						// modo colores
						.then(Commands.literal("top")
								.then(Commands.literal("on").executes(context -> {
									FusionGraft.setTops(true);
									feedback(context.getSource(), Component.translatable("command.fusionmon.visual.top.on"));
									return 1;
								}))
								.then(Commands.literal("off").executes(context -> {
									FusionGraft.setTops(false);
									feedback(context.getSource(), Component.translatable("command.fusionmon.visual.top.off"));
									return 1;
								})))
						// /fusionvisual align pivot|skull|base: cabeza pegada pivote con pivote, cráneo por cráneo o base con
						// base (ver FusionGraft.Align)
						.then(Commands.literal("align")
								.then(Commands.literal("pivot").executes(context -> {
									FusionGraft.setAlign(FusionGraft.Align.PIVOT);
									feedback(context.getSource(), Component.translatable("command.fusionmon.visual.align.pivot"));
									return 1;
								}))
								.then(Commands.literal("skull").executes(context -> {
									FusionGraft.setAlign(FusionGraft.Align.SKULL);
									feedback(context.getSource(), Component.translatable("command.fusionmon.visual.align.skull"));
									return 1;
								}))
								.then(Commands.literal("base").executes(context -> {
									FusionGraft.setAlign(FusionGraft.Align.BASE);
									feedback(context.getSource(), Component.translatable("command.fusionmon.visual.align.base"));
									return 1;
								})));
			}
			dispatcher.register(visual);
		});

		if (dev || Chimera.recordingTools()) {
			// /fusionviewer: visor de TODAS las fusiones (FusionDexScreen), para probar visuales y, con creatorTools en
			// config/fusionmon.json, para que los creadores de contenido hagan renders (P). No se llama /fusionalbum:
			// ese es el del jugador, con solo sus fusiones descubiertas (y un comando de cliente taparía al del servidor).
			// La pantalla se abre en la siguiente vuelta del bucle del juego: al terminar un comando, Minecraft cierra el
			// chat, y cerraría también una pantalla abierta aquí mismo
			NeoForge.EVENT_BUS.addListener(RegisterClientCommandsEvent.class, event ->
					event.getDispatcher().register(Commands.literal("fusionviewer").executes(context -> {
						Minecraft client = Minecraft.getInstance();
						client.tell(() -> client.setScreen(new FusionDexScreen()));
						return 1;
					})));
		}
		if (dev) {
			// /fusioninspect: inspector de especies (SpeciesInspectorScreen), para revisar una a una lo que detecta el
			// graft
			NeoForge.EVENT_BUS.addListener(RegisterClientCommandsEvent.class, event ->
					event.getDispatcher().register(Commands.literal("fusioninspect").executes(context -> {
						Minecraft client = Minecraft.getInstance();
						client.tell(() -> client.setScreen(new SpeciesInspectorScreen()));
						return 1;
					})));
		}

		// Las texturas de fusión se generan a partir de las de Cobblemon: si se recargan los recursos
		// (F3+T, otro resource pack), hay que volver a generarlas
		// Chimera: /chimera scan lists every loaded model that would only fuse as colours (client-side, on demand)
		NeoForge.EVENT_BUS.addListener(RegisterClientCommandsEvent.class, event -> event.getDispatcher().register(
				Commands.literal("chimera").then(Commands.literal("scan").executes(context -> {
					feedback(context.getSource(), ChimeraScan.run());
					return 1;
				}))));

		modBus.addListener(RegisterClientReloadListenersEvent.class, event -> event.registerReloadListener(
				(ResourceManagerReloadListener) (ResourceManager resourceManager) -> {
					FusionTextures.clear();
					// Chimera: per-species fix files from resource packs
					de.nimmerland.chimera.client.model.ChimeraAnatomy.reload(resourceManager);
					// Con los modelos nuevos (otro resource pack...) una pareja que falló puede ir bien
					FusionGraft.clearFailures();
				}));
	}
}
