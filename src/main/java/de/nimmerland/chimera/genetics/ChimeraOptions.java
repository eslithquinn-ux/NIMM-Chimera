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
        // MissingNo. fusions are always Chaos (Es, 2026-12-26), also ones saved with another tier
        if (de.nimmerland.chimera.fusion.FusionCorruption.isCorrupted(fusion)) {
            return FusionMode.CHAOS;
        }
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
        for (int i = 0; i < list.size() && types.size() < MAX_TYPES; i++) {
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

    /** A fusion has at most three types (Es, 2026-12-25: "choose 3 typings if the mons allow it"). */
    public static final int MAX_TYPES = 3;

    /**
     * Types a part's form carries beyond its normal two (Nimmermore's Soul on Soulbond mons, an Astral third type):
     * an exclusive typing always comes with the Pokémon, so they are always on the fusion and never picked.
     */
    public static Set<ElementalType> forcedTypes(Pokemon head, Pokemon body) {
        Set<ElementalType> forced = new LinkedHashSet<>();
        for (Pokemon part : new Pokemon[]{head, body}) {
            int index = 0;
            for (ElementalType type : part.getForm().getTypes()) {
                if (index++ >= 2 && type != null) {
                    forced.add(type);
                }
            }
        }
        return forced;
    }

    /** The types a fusion of these two may pick from (server check against cheating clients): their normal types. */
    public static Set<ElementalType> allowedTypes(Pokemon head, Pokemon body) {
        Set<ElementalType> allowed = new LinkedHashSet<>();
        head.getForm().getTypes().forEach(allowed::add);
        body.getForm().getTypes().forEach(allowed::add);
        allowed.removeAll(forcedTypes(head, body));
        return allowed;
    }

    /**
     * How many types the player may pick: up to three when the two parts bring three or more different types, minus
     * the exclusive types that come anyway (so a fusion never has more than three). At least one.
     */
    public static int maxPicks(Pokemon head, Pokemon body) {
        int free = MAX_TYPES - forcedTypes(head, body).size();
        return Math.max(1, Math.min(free, allowedTypes(head, body).size()));
    }

    /**
     * A valid custom typing from the client's request: 1 to maxPicks different types, all from the two parts, in the
     * picked order. Returns an empty list (= calculated typing) for anything else.
     */
    public static List<String> validTypes(Pokemon head, Pokemon body, String... picked) {
        Set<ElementalType> allowed = allowedTypes(head, body);
        int max = maxPicks(head, body);
        List<String> types = new ArrayList<>();
        for (String name : picked) {
            if (name == null || name.isEmpty()) {
                break;
            }
            ElementalType type = ElementalTypes.get(name);
            if (type == null || !allowed.contains(type)) {
                return types.isEmpty() ? List.of() : List.copyOf(types);
            }
            if (!types.contains(type.getName()) && types.size() < max) {
                types.add(type.getName());
            }
        }
        return List.copyOf(types);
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
