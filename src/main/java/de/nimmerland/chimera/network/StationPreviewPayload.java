/*
 * NIMM Chimera - Fusion Station. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.network;

import de.nimmerland.chimera.Chimera;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to client: the preview for a request. preview = calculated typing, base stats, name and the 3D model
 * (Base Fusion look); chimeraPreview = the same with the genome this pair WILL get (Chaos look; the client adds the
 * merge aspect for the Chimera Fusion look). The genome is fixed per pair, so what you see is what you get.
 * Prices: one per tier. allowedTypes = the types the typing picker may offer. rarity = the
 * genome's rarity id.
 */
public record StationPreviewPayload(int requestId, FusionPreview preview, FusionPreview chimeraPreview,
                                    List<String> allowedTypes, String rarity, long priceBase,
                                    long priceChimera, long priceChaos, int maxTypes) implements CustomPacketPayload {

    public static final Type<StationPreviewPayload> TYPE = new Type<>(Chimera.id("station_preview"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StationPreviewPayload> CODEC =
            StreamCodec.ofMember(StationPreviewPayload::write, StationPreviewPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(requestId);
        preview.write(buf);
        chimeraPreview.write(buf);
        buf.writeVarInt(allowedTypes.size());
        for (String type : allowedTypes) {
            buf.writeUtf(type, 64);
        }
        buf.writeUtf(rarity, 32);
        buf.writeVarLong(priceBase);
        buf.writeVarLong(priceChimera);
        buf.writeVarLong(priceChaos);
        buf.writeVarInt(maxTypes);
    }

    private static StationPreviewPayload read(RegistryFriendlyByteBuf buf) {
        int requestId = buf.readVarInt();
        FusionPreview preview = FusionPreview.read(buf);
        FusionPreview chimera = FusionPreview.read(buf);
        int count = Math.min(buf.readVarInt(), 8);
        List<String> types = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            types.add(buf.readUtf(64));
        }
        return new StationPreviewPayload(requestId, preview, chimera, types, buf.readUtf(32), buf.readVarLong(),
                buf.readVarLong(), buf.readVarLong(), buf.readVarInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
