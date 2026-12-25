/*
 * NIMM Chimera - per-fusion options. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.genetics;

import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.api.types.ElementalTypes;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What the player chose in the Fusion Station for one fusion: the mode and, optionally, a custom typing picked from
 * the types of its two parts. Kept in persistentData next to the fusion data, so it travels with the Pokémon.
 */
public final class ChimeraOptions {

    public static final String KEY = "nimm_chimera_options";
    private static final String MODE = "mode";
    private static final String TYPES = "types";

    private ChimeraOptions() {
    }

    /**
     * Saves the choice on a fusion. Types are by Cobblemon type name ("fire"); an empty list = the calculated typing.
     */
    public static void write(Pokemon fusion, FusionMode mode, List<String> types) {
        CompoundTag tag = new CompoundTag();
        tag.putString(MODE, mode.storageName());
        ListTag list = new ListTag();
        for (String type : types) {
            list.add(StringTag.valueOf(type));
        }
        tag.put(TYPES, list);
        fusion.getPersistentData().put(KEY, tag);
    }

    public static FusionMode mode(Pokemon fusion) {
        CompoundTag data = fusion.getPersistentData();
        // Fusions from before the Lab (no options) are parts swaps: Chaos
        if (data == null || !data.contains(KEY)) {
            return FusionMode.CHAOS;
        }
        FusionMode mode = FusionMode.byName(data.getCompound(KEY).getString(MODE));
        return mode == null ? FusionMode.CHAOS : mode;
    }

    /** The custom typing, or null if the fusion uses the calculated one. */
    public static List<ElementalType> customTypes(Pokemon fusion) {
        CompoundTag data = fusion.getPersistentData();
        if (data == null || !data.contains(KEY)) {
            return null;
        }
        ListTag list = data.getCompound(KEY).getList(TYPES, Tag.TAG_STRING);
        if (list.isEmpty()) {
            return null;
        }
        List<ElementalType> types = new ArrayList<>(2);
        for (int i = 0; i < list.size() && types.size() < 2; i++) {
            ElementalType type = ElementalTypes.get(list.getString(i));
            if (type != null && !types.contains(type)) {
                types.add(type);
            }
        }
        return types.isEmpty() ? null : List.copyOf(types);
    }

    public static void clear(Pokemon pokemon) {
        CompoundTag data = pokemon.getPersistentData();
        if (data != null) {
            data.remove(KEY);
        }
    }

    /** The types a fusion of these two may pick from (server check against cheating clients). */
    public static Set<ElementalType> allowedTypes(Pokemon head, Pokemon body) {
        Set<ElementalType> allowed = new LinkedHashSet<>();
        head.getForm().getTypes().forEach(allowed::add);
        body.getForm().getTypes().forEach(allowed::add);
        return allowed;
    }

    /**
     * A valid custom typing from the client's request: 1 or 2 different types, all from the two parts. Returns an
     * empty list (= calculated typing) for anything else.
     */
    public static List<String> validTypes(Pokemon head, Pokemon body, String primary, String secondary) {
        Set<ElementalType> allowed = allowedTypes(head, body);
        ElementalType first = primary == null || primary.isEmpty() ? null : ElementalTypes.get(primary);
        ElementalType second = secondary == null || secondary.isEmpty() ? null : ElementalTypes.get(secondary);
        if (first == null || !allowed.contains(first)) {
            return List.of();
        }
        if (second == null || second == first) {
            return List.of(first.getName());
        }
        if (!allowed.contains(second)) {
            return List.of();
        }
        return List.of(first.getName(), second.getName());
    }

    /** Short tag for the battle species id, so two fusions of the same pair with different typings don't clash. */
    public static String typingSuffix(Pokemon fusion) {
        List<ElementalType> types = customTypes(fusion);
        if (types == null) {
            return "";
        }
        StringBuilder suffix = new StringBuilder("t");
        for (ElementalType type : types) {
            suffix.append(type.getName().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", ""));
        }
        return suffix.toString();
    }
}
