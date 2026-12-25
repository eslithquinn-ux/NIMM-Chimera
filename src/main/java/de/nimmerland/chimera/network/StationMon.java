/*
 * NIMM Chimera - Fusion Station. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

import java.util.ArrayList;
import java.util.List;

/**
 * One Pokémon as the Fusion Station shows it: its view (name, level, types, model), its type ids (for the typing
 * picker) and its nature and ability (for the "take nature / ability from" choice).
 */
public record StationMon(FusionPartView view, List<String> typeIds, Component nature, Component natureEffect,
                         Component ability, Component abilityDescription) {

    public void write(RegistryFriendlyByteBuf buf) {
        view.write(buf);
        buf.writeVarInt(typeIds.size());
        for (String id : typeIds) {
            buf.writeUtf(id, 64);
        }
        ComponentSerialization.STREAM_CODEC.encode(buf, nature);
        ComponentSerialization.STREAM_CODEC.encode(buf, natureEffect);
        ComponentSerialization.STREAM_CODEC.encode(buf, ability);
        ComponentSerialization.STREAM_CODEC.encode(buf, abilityDescription);
    }

    public static StationMon read(RegistryFriendlyByteBuf buf) {
        FusionPartView view = FusionPartView.read(buf);
        int count = Math.min(buf.readVarInt(), 8);
        List<String> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(buf.readUtf(64));
        }
        return new StationMon(view, ids,
                ComponentSerialization.STREAM_CODEC.decode(buf), ComponentSerialization.STREAM_CODEC.decode(buf),
                ComponentSerialization.STREAM_CODEC.decode(buf), ComponentSerialization.STREAM_CODEC.decode(buf));
    }
}
