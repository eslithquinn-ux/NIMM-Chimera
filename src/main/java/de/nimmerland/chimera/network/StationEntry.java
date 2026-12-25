/*
 * NIMM Chimera - Fusion Station. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.network;

import net.minecraft.network.RegistryFriendlyByteBuf;

import java.util.UUID;

/**
 * A party slot in the Fusion Station. For a fusion it also carries its two parts (head and body), so the station can
 * show them and re-fuse them in another order, mode or typing; mode is the fusion's FusionMode ordinal.
 */
public record StationEntry(UUID id, StationMon mon, boolean fusion, int mode, String rarity, StationMon head,
                           StationMon body, long separatePrice) {

    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeUUID(id);
        mon.write(buf);
        buf.writeBoolean(fusion);
        if (fusion) {
            buf.writeVarInt(mode);
            buf.writeUtf(rarity, 32);
            head.write(buf);
            body.write(buf);
            buf.writeVarLong(separatePrice);
        }
    }

    public static StationEntry read(RegistryFriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        StationMon mon = StationMon.read(buf);
        if (!buf.readBoolean()) {
            return new StationEntry(id, mon, false, 0, "", null, null, 0);
        }
        int mode = buf.readVarInt();
        String rarity = buf.readUtf(32);
        StationMon head = StationMon.read(buf);
        StationMon body = StationMon.read(buf);
        return new StationEntry(id, mon, true, mode, rarity, head, body, buf.readVarLong());
    }
}
