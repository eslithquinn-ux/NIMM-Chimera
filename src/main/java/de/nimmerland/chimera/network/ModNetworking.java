/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.network;

import de.nimmerland.chimera.FusionConfig;
import de.nimmerland.chimera.FusionSafety;
import de.nimmerland.chimera.fusion.FusionDiscovery;
import de.nimmerland.chimera.fusion.FusionMegas;
import de.nimmerland.chimera.fusion.FusionSelection;
import de.nimmerland.chimera.fusion.FusionStation;
import de.nimmerland.chimera.fusion.FusionWorldAnimation;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.Consumer;

/**
 * Registra los mensajes propios de Chimera (parte común; el receptor del cliente está en ChimeraClient).
 * NeoForge port: payloads are registered on RegisterPayloadHandlersEvent; client handlers are looked up through
 * {@link #clientHandlers}, which ChimeraClient fills in on the client only (so no client classes load on a server).
 */
public final class ModNetworking {

    /** Set by the client entrypoint. Stays a no-op on dedicated servers (they never receive S2C payloads). */
    public static ClientHandlers clientHandlers = new ClientHandlers() { };

    public interface ClientHandlers {
        default void openFusionScreen(OpenFusionScreenPayload payload) { }
        default void openUnfuseScreen(OpenUnfuseScreenPayload payload) { }
        default void openFusionAlbum(OpenFusionAlbumPayload payload) { }
        default void fusionResult(FusionResultPayload payload) { }
        default void rules(FusionRulesPayload payload) { }
        default void openStation(OpenStationPayload payload) { }
        default void stationPreview(StationPreviewPayload payload) { }
        default void labFx(LabFxPayload payload) { }
    }

    private ModNetworking() {
    }

    public static void initialize(IEventBus modBus) {
        modBus.addListener(RegisterPayloadHandlersEvent.class, event -> {
            // optional(): a client without Chimera can still join (it just can't fuse)
            PayloadRegistrar registrar = event.registrar("1").optional();
            registrar.playToClient(OpenFusionScreenPayload.TYPE, OpenFusionScreenPayload.CODEC,
                    (payload, context) -> clientHandlers.openFusionScreen(payload));
            registrar.playToClient(OpenUnfuseScreenPayload.TYPE, OpenUnfuseScreenPayload.CODEC,
                    (payload, context) -> clientHandlers.openUnfuseScreen(payload));
            registrar.playToClient(OpenFusionAlbumPayload.TYPE, OpenFusionAlbumPayload.CODEC,
                    (payload, context) -> clientHandlers.openFusionAlbum(payload));
            registrar.playToClient(FusionResultPayload.TYPE, FusionResultPayload.CODEC,
                    (payload, context) -> clientHandlers.fusionResult(payload));
            registrar.playToClient(FusionRulesPayload.TYPE, FusionRulesPayload.CODEC,
                    (payload, context) -> clientHandlers.rules(payload));
            registrar.playToClient(OpenStationPayload.TYPE, OpenStationPayload.CODEC,
                    (payload, context) -> clientHandlers.openStation(payload));
            registrar.playToClient(StationPreviewPayload.TYPE, StationPreviewPayload.CODEC,
                    (payload, context) -> clientHandlers.stationPreview(payload));
            registrar.playToClient(LabFxPayload.TYPE, LabFxPayload.CODEC,
                    (payload, context) -> clientHandlers.labFx(payload));
            registrar.playToServer(StationPreviewRequestPayload.TYPE, StationPreviewRequestPayload.CODEC,
                    (payload, context) -> withPlayer(context, player -> FusionStation.handlePreview(player, payload)));
            registrar.playToServer(StationActionPayload.TYPE, StationActionPayload.CODEC,
                    (payload, context) -> withPlayer(context, player -> FusionStation.handleAction(player, payload)));
            // NeoForge runs these on the main server thread (same as Fabric did): the party can be touched directly
            registrar.playToServer(FusionChoicePayload.TYPE, FusionChoicePayload.CODEC,
                    (payload, context) -> withPlayer(context, player -> FusionSelection.handleChoice(player, payload)));
            registrar.playToServer(UnfuseChoicePayload.TYPE, UnfuseChoicePayload.CODEC,
                    (payload, context) -> withPlayer(context, player -> FusionSelection.handleUnfuseChoice(player, payload)));
        });

        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                FusionSelection.forget(player);
                FusionStation.forget(player);
                // Una fusión animándose en el mundo se hace ya: el inyector está gastado
                FusionWorldAnimation.finishFor(player);
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> {
            if (!(event.getEntity() instanceof ServerPlayer player)) {
                return;
            }
            // Las fusiones creadas antes de que existiera el registro cuentan como descubiertas (una vez por jugador)
            FusionDiscovery.registerExisting(player);
            try {
                // Pokémon que no volvían a la Poké Ball por una animación de Mega Showdown que se cortó
                FusionMegas.clearStuckAnimations(player);
            } catch (RuntimeException e) {
                FusionSafety.failed("animaciones de Mega Showdown a medias", e);
            }
            // Las opciones del servidor que el cliente necesita (un cliente sin el mod no lo conoce)
            send(player, new FusionRulesPayload(FusionConfig.configuredStatBonusPercent(),
                    FusionConfig.forceColorsMode(), FusionConfig.configuredChaosStatBonusPercent()));
        });
    }

    private static void withPlayer(IPayloadContext context, Consumer<ServerPlayer> action) {
        if (context.player() instanceof ServerPlayer player) {
            action.accept(player);
        }
    }

    /** To every player (with Chimera) who has this chunk loaded, e.g. the Lab's animation. */
    public static void sendNear(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos,
                                CustomPacketPayload payload) {
        for (ServerPlayer player : level.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(pos),
                false)) {
            send(player, payload);
        }
    }

    /** Server to client; silently skipped when the client doesn't have Chimera. */
    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }
}
