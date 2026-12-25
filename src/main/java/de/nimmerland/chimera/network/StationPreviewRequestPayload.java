/*
 * NIMM Chimera - Fusion Station. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.network;

import de.nimmerland.chimera.Chimera;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/**
 * Client to server: "show me this fusion". Either two party Pokémon (head, body) or, with refuse, the parts of the
 * fusion headId (body unused) with swapped = its old body becomes the head. Only sent when the selection changes.
 */
public record StationPreviewRequestPayload(int requestId, UUID headId, UUID bodyId, boolean refuse, boolean swapped)
        implements CustomPacketPayload {

    public static final Type<StationPreviewRequestPayload> TYPE = new Type<>(Chimera.id("station_preview_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StationPreviewRequestPayload> CODEC =
            StreamCodec.ofMember(StationPreviewRequestPayload::write, StationPreviewRequestPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(requestId);
        buf.writeUUID(headId);
        buf.writeUUID(bodyId);
        buf.writeBoolean(refuse);
        buf.writeBoolean(swapped);
    }

    private static StationPreviewRequestPayload read(RegistryFriendlyByteBuf buf) {
        return new StationPreviewRequestPayload(buf.readVarInt(), buf.readUUID(), buf.readUUID(), buf.readBoolean(),
                buf.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
