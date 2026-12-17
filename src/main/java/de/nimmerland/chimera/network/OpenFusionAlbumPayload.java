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

import java.util.List;

/**
 * Servidor → cliente: "abre el Fusion Album con estas fusiones descubiertas" (claves de FusionDiscovery, de la más
 * reciente a la más antigua). El cliente las convierte en especies y formas y las pinta él.
 */
public record OpenFusionAlbumPayload(List<String> discovered) implements CustomPacketPayload {

    public static final Type<OpenFusionAlbumPayload> TYPE = new Type<>(Chimera.id("open_fusion_album"));
    public static final StreamCodec<ByteBuf, OpenFusionAlbumPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), OpenFusionAlbumPayload::discovered,
            OpenFusionAlbumPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
