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
 * Client to server: a button in the Fusion Station. The server checks everything again (party, battle, injector,
 * typing) and never trusts this blindly.
 * FUSE: headId + bodyId from the party. REFUSE: the fusion headId, its parts swapped or not. SEPARATE: the fusion
 * headId. CLOSE: the screen was closed. primaryType/secondaryType: "" = calculated typing.
 */
public record StationActionPayload(Action action, UUID headId, UUID bodyId, boolean swapped, int mode,
                                   String primaryType, String secondaryType, String tertiaryType,
                                   boolean natureFromBody,
                                   boolean abilityFromBody) implements CustomPacketPayload {

    public enum Action { FUSE, REFUSE, SEPARATE, CLOSE }

    public static final Type<StationActionPayload> TYPE = new Type<>(Chimera.id("station_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StationActionPayload> CODEC =
            StreamCodec.ofMember(StationActionPayload::write, StationActionPayload::read);

    public static StationActionPayload close() {
        return new StationActionPayload(Action.CLOSE, new UUID(0, 0), new UUID(0, 0), false, 0, "", "", "",
                false, false);
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeEnum(action);
        buf.writeUUID(headId);
        buf.writeUUID(bodyId);
        buf.writeBoolean(swapped);
        buf.writeVarInt(mode);
        buf.writeUtf(primaryType, 64);
        buf.writeUtf(secondaryType, 64);
        buf.writeUtf(tertiaryType, 64);
        buf.writeBoolean(natureFromBody);
        buf.writeBoolean(abilityFromBody);
    }

    private static StationActionPayload read(RegistryFriendlyByteBuf buf) {
        return new StationActionPayload(buf.readEnum(Action.class), buf.readUUID(), buf.readUUID(), buf.readBoolean(),
                buf.readVarInt(), buf.readUtf(64), buf.readUtf(64), buf.readUtf(64), buf.readBoolean(),
                buf.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
