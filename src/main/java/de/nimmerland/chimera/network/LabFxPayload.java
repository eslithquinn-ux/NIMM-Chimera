/*
 * NIMM Chimera - Chimera Lab effect message. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.network;

import de.nimmerland.chimera.Chimera;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to every player near a Lab: play its fusion (kind 0) or defusion (kind 1) animation. One small message per
 * fusion; everything else (beams, flash, particles, sounds) is drawn on the players' own PCs.
 */
public record LabFxPayload(BlockPos core, byte kind) implements CustomPacketPayload {

    public static final byte FUSE = 0;
    public static final byte SEPARATE = 1;

    public static final Type<LabFxPayload> TYPE = new Type<>(Chimera.id("lab_fx"));
    public static final StreamCodec<ByteBuf, LabFxPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LabFxPayload::core,
            ByteBufCodecs.BYTE, LabFxPayload::kind,
            LabFxPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
