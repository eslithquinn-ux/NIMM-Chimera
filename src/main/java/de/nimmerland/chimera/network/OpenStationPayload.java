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
 * Server to client: open (or refresh, if it is already open) the Fusion Station with the player's party.
 * bodyRoom: whether separating has room for the body (party or PC). injectors: Fusion Injectors in the inventory.
 */
/**
 * balance: the player's Poke dollars (Long.MAX_VALUE without CobbleDollars); free: creative mode or no economy;
 * lab: opened from a Chimera Lab (false = Fusion Injector).
 */
public record OpenStationPayload(List<StationEntry> entries, boolean bodyRoom, long balance, boolean free,
                                 boolean lab, boolean refresh)
        implements CustomPacketPayload {

    public static final Type<OpenStationPayload> TYPE = new Type<>(Chimera.id("open_station"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenStationPayload> CODEC =
            StreamCodec.ofMember(OpenStationPayload::write, OpenStationPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(entries.size());
        for (StationEntry entry : entries) {
            entry.write(buf);
        }
        buf.writeBoolean(bodyRoom);
        buf.writeVarLong(balance);
        buf.writeBoolean(free);
        buf.writeBoolean(lab);
        buf.writeBoolean(refresh);
    }

    private static OpenStationPayload read(RegistryFriendlyByteBuf buf) {
        int count = Math.min(buf.readVarInt(), 6);
        List<StationEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            entries.add(StationEntry.read(buf));
        }
        return new OpenStationPayload(entries, buf.readBoolean(), buf.readVarLong(), buf.readBoolean(), buf.readBoolean(),
                buf.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
