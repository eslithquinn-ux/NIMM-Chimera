/*
 * NIMM Chimera - per-species fix files. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.nimmerland.chimera.Chimera;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.Reader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Small per-species fix files for the graft engine, loaded from resource packs:
 * {@code assets/<any namespace>/chimera_anatomy/<species>.json} (file name = species id path, e.g. "emboar.json").
 *
 * These are corrections, not hand-made models. Every field is optional:
 * <pre>
 * {
 *   "head_scale": 0.8,          // as donor: size of its grafted head (multiplier)
 *   "part_scale": 0.7,          // as donor: size of its inherited wings, fins, crests, limbs
 *   "tail_scale": 1.0,          // as donor: size of its inherited tail
 *   "gives_tail": true,         // as donor: may pass its tail on
 *   "gives_parts": true,        // as donor: may pass wings/fins/crests/limbs on
 *   "never_give": ["tongue"],   // as donor: bone names never passed on
 *   "keeps": ["wing"],          // as host: part groups it always keeps (never replaced)
 *   "head_bone": "skull_main",  // both roles: the model's head bone, when it isn't found by name
 *   "tail_bone": "tail_base"    // both roles: the model's tail bone, when it isn't found by name
 * }
 * </pre>
 */
public final class ChimeraAnatomy {

    public record Rules(float headScale, float partScale, float tailScale, boolean givesTail, boolean givesParts,
                        Set<String> neverGive, Set<String> keeps, String headBone, String tailBone) {
        static final Rules DEFAULT = new Rules(1F, 1F, 1F, true, true, Set.of(), Set.of(), null, null);
    }

    private static final String FOLDER = "chimera_anatomy";
    private static volatile Map<String, Rules> rules = Map.of();

    private ChimeraAnatomy() {
    }

    /** Rules for a species (by id path, e.g. "charizard"); never null. */
    public static Rules of(String species) {
        if (species == null) {
            return Rules.DEFAULT;
        }
        int colon = species.indexOf(':');
        String path = (colon >= 0 ? species.substring(colon + 1) : species).toLowerCase(Locale.ROOT);
        return rules.getOrDefault(path, Rules.DEFAULT);
    }

    public static Rules of(ResourceLocation species) {
        return species == null ? Rules.DEFAULT : of(species.getPath());
    }

    /** Called on resource reload (client). */
    public static void reload(ResourceManager manager) {
        Map<String, Rules> loaded = new HashMap<>();
        for (Map.Entry<ResourceLocation, Resource> entry
                : manager.listResources(FOLDER, location -> location.getPath().endsWith(".json")).entrySet()) {
            String path = entry.getKey().getPath();
            String species = path.substring(path.lastIndexOf('/') + 1, path.length() - ".json".length());
            try (Reader reader = entry.getValue().openAsReader()) {
                loaded.put(species.toLowerCase(Locale.ROOT), parse(JsonParser.parseReader(reader).getAsJsonObject()));
            } catch (Exception e) {
                // A broken fix file only loses its own fixes
                Chimera.LOGGER.warn("Chimera: could not read anatomy file {}: {}", entry.getKey(), e.toString());
            }
        }
        rules = Map.copyOf(loaded);
        Chimera.LOGGER.info("Chimera: loaded {} anatomy fix files", loaded.size());
    }

    static Rules parse(JsonObject json) {
        return new Rules(
                clampScale(number(json, "head_scale")),
                clampScale(number(json, "part_scale")),
                clampScale(number(json, "tail_scale")),
                bool(json, "gives_tail"),
                bool(json, "gives_parts"),
                strings(json, "never_give"),
                strings(json, "keeps"),
                text(json, "head_bone"),
                text(json, "tail_bone"));
    }

    private static float number(JsonObject json, String key) {
        return json.has(key) ? json.get(key).getAsFloat() : 1F;
    }

    private static float clampScale(float value) {
        return Math.clamp(value, 0.1F, 3F);
    }

    private static String text(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString().toLowerCase(Locale.ROOT) : null;
    }

    /** Species that have a fix file (for /chimera scan). */
    public static Set<String> species() {
        return rules.keySet();
    }

    private static boolean bool(JsonObject json, String key) {
        return !json.has(key) || json.get(key).getAsBoolean();
    }

    private static Set<String> strings(JsonObject json, String key) {
        if (!json.has(key) || !json.get(key).isJsonArray()) {
            return Set.of();
        }
        JsonArray array = json.getAsJsonArray(key);
        Set<String> values = new HashSet<>();
        for (JsonElement element : array) {
            values.add(element.getAsString().toLowerCase(Locale.ROOT));
        }
        return Set.copyOf(values);
    }
}
