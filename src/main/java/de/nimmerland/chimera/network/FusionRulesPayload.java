/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.network;

import de.nimmerland.chimera.Chimera;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Servidor → cliente, al conectarse: las opciones del servidor que cambian lo que hace el cliente por su cuenta. Los
 * stats del Fusion Album (si no, el Album enseñaría unos stats y el combate usaría otros) y si el servidor obliga a
 * todos a ver las fusiones en modo colores (interruptor de emergencia, ver FusionConfig).
 */
public record FusionRulesPayload(int statBonusPercent, boolean forceColorsMode, int chaosStatBonusPercent) implements CustomPacketPayload {

    public static final Type<FusionRulesPayload> TYPE = new Type<>(Chimera.id("rules"));
    public static final StreamCodec<ByteBuf, FusionRulesPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FusionRulesPayload::statBonusPercent,
            ByteBufCodecs.BOOL, FusionRulesPayload::forceColorsMode,
            ByteBufCodecs.VAR_INT, FusionRulesPayload::chaosStatBonusPercent,
            FusionRulesPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
