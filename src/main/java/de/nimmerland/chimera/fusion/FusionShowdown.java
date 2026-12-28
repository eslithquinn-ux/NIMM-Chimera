/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.fusion;

import de.nimmerland.chimera.FusionConfig;
import de.nimmerland.chimera.FusionSafety;
import de.nimmerland.chimera.Chimera;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.pokemon.stats.Stat;
import com.cobblemon.mod.common.api.types.ElementalType;
import de.nimmerland.chimera.genetics.ChimeraOptions;
import de.nimmerland.chimera.genetics.FusionMode;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.battles.runner.ShowdownService;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.util.DistributionUtilsKt;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Hace que Showdown (el motor de combate de Cobblemon) conozca las fusiones.
 *
 * Showdown saca tipos y stats base de la especie que le dice Cobblemon (Pokemon.showdownId()).
 * Para cada fusión registramos una especie propia, p. ej. "fusionmonbulbasaurxcharmander",
 * y PokemonMixin hace que showdownId() devuelva ese identificador.
 */
public final class FusionShowdown {

    private static final Gson GSON = new Gson();

    /** Campos de la especie de la cabeza que no tienen sentido en una fusión (formas, evoluciones, objetos requeridos...). */
    private static final List<String> REMOVED_FIELDS = List.of(
            "num", "otherFormes", "formeOrder", "preevo", "evos", "canGigantamax",
            "requiredMove", "requiredItem", "requiredItems", "maxHP", "battleOnly", "changesFrom");

    private FusionShowdown() {
    }

    /**
     * Especies de fusión que no se han podido registrar en Showdown. Para ellas showdownId() devuelve la especie de
     * la cabeza (ver PokemonMixin): Showdown no conocería la de la fusión y el combate no podría empezar.
     */
    private static final Set<String> FAILED = new HashSet<>();

    public static String speciesId(FormData head, FormData body) {
        return "fusionmon" + head.showdownId() + "x" + body.showdownId();
    }

    /** The battle species of this fusion: with a custom typing (Fusion Station) it is its own species. */
    public static String speciesId(Pokemon pokemon, FormData head, FormData body) {
        return speciesId(head, body) + ChimeraOptions.typingSuffix(pokemon) + modeSuffix(pokemon);
    }

    /** Each tier has its own stats and types for the same two parts, so each is its own species. */
    static String modeSuffix(Pokemon pokemon) {
        return switch (ChimeraOptions.mode(pokemon)) {
            case CHAOS -> "chaos";
            case BASE -> BaseFusion.oneHp(pokemon) ? "baseonehp" : "base";
            case CHIMERA -> "";
        };
    }

    /** Si se puede decir a Showdown que esta fusión es su propia especie (si no, peleará como su cabeza). */
    public static boolean isUsable(String speciesId) {
        return !FAILED.contains(speciesId);
    }

    /** Se llama justo antes de que Cobblemon arranque el combate en Showdown. */
    public static void registerFusions(PokemonBattle battle) {
        Map<String, String> species = new LinkedHashMap<>();
        // Fusiones que pueden megaevolucionar en este combate: su especie → {target: la fusión en mega, item: piedra o
        // move: Ascenso Draco}; y las que pueden hacer la Ultraexplosión (Showdown la mira aparte, canUltraBurst)
        Map<String, JsonObject> megas = new LinkedHashMap<>();
        Map<String, JsonObject> ultras = new LinkedHashMap<>();
        for (BattleActor actor : battle.getActors()) {
            for (BattlePokemon battlePokemon : actor.getPokemonList()) {
                Pokemon pokemon = battlePokemon.getEffectedPokemon();
                FormData head = FusionData.activeHeadForm(pokemon);
                FormData body = FusionData.bodyForm(pokemon);
                if (head == null || body == null) {
                    continue;
                }
                String id = speciesId(pokemon, head, body);
                if (species.containsKey(id)) {
                    continue;
                }
                // Cada fusión por separado: una que falle no deja sin registrar a las demás
                try {
                    species.put(id, speciesJson(head, body, id, null, "Mega", ChimeraOptions.customTypes(pokemon),
                            FusionCorruption.types(pokemon), ChimeraOptions.mode(pokemon), BaseFusion.oneHp(pokemon)));
                    FAILED.remove(id);
                } catch (RuntimeException e) {
                    FAILED.add(id);
                    Chimera.LOGGER.error("No se ha podido preparar la fusión {} para Showdown: pelea como su cabeza",
                            id, e);
                    continue;
                }
                addMega(pokemon, id, species, megas, ultras);
                addSoulbond(pokemon, species);
            }
        }

        if (species.isEmpty()) {
            return;
        }

        try {
            ShowdownService.Companion.getService().sendRegistryData(species, "species");
        } catch (Exception e) {
            // Si falla, el combate sigue (las fusiones pelean como su cabeza) en vez de romperse
            FAILED.addAll(species.keySet());
            Chimera.LOGGER.error("No se han podido registrar las fusiones en Showdown: {}", species.keySet(), e);
            return;
        }
        FusionShowdownMegas.send(megas, ultras);
    }

    /**
     * Si la fusión puede megaevolucionar o hacer la Ultraexplosión en combate (FusionMegas.battleMega,
     * FusionUltra.battleUltra), registra también esa especie y su entrada para FusionShowdownMegas. Si falla, solo se
     * queda sin ella.
     */
    private static void addMega(Pokemon pokemon, String id, Map<String, String> species,
                                Map<String, JsonObject> megas, Map<String, JsonObject> ultras) {
        try {
            RegistryAccess registryAccess = DistributionUtilsKt.server().registryAccess();
            addEntry(pokemon, FusionMegas.battleMega(pokemon, registryAccess), id, species, megas);
            addEntry(pokemon, FusionUltra.battleUltra(pokemon, registryAccess), id, species, ultras);
        } catch (RuntimeException | LinkageError e) {
            FusionSafety.failed("megas de las fusiones en combate", e);
        }
    }

    /**
     * Chimera: a fusion with a Nimmermore Soulbond part also registers its transformed species, which Nimmermore's
     * battle button changes to (FusionSoulbond.showdownForm). Its ability comes from the Soulbond form (Dreambound).
     */
    private static void addSoulbond(Pokemon pokemon, Map<String, String> species) {
        try {
            FusionSoulbond.Part part = FusionSoulbond.part(pokemon);
            if (part == null) {
                return;
            }
            FormData head = FusionData.activeHeadForm(pokemon);
            FormData body = FusionData.bodyForm(pokemon);
            if (part == FusionSoulbond.Part.HEAD) {
                head = FusionSoulbond.soulbondForm(head.getSpecies());
            } else {
                body = FusionSoulbond.soulbondForm(body.getSpecies());
            }
            if (head == null || body == null) {
                return;
            }
            String id = speciesId(head, body) + modeSuffix(pokemon);
            if (!species.containsKey(id)) {
                species.put(id, speciesJson(head, body, id,
                        part == FusionSoulbond.Part.HEAD ? FusionPart.HEAD : FusionPart.BODY, "Soulbond", null,
                        FusionCorruption.types(pokemon), ChimeraOptions.mode(pokemon), BaseFusion.oneHp(pokemon)));
            }
        } catch (RuntimeException e) {
            FusionSafety.failed("Soulbond de las fusiones en combate", e);
        }
    }

    private static void addEntry(Pokemon pokemon, FusionMegas.BattleMega mega, String id, Map<String, String> species,
                                 Map<String, JsonObject> entries) {
        if (mega == null) {
            return;
        }
        String targetId = speciesId(mega.head(), mega.body()) + modeSuffix(pokemon);
        if (!species.containsKey(targetId)) {
            species.put(targetId, speciesJson(mega.head(), mega.body(), targetId, mega.part(),
                    mega.ultra() ? "Ultra" : "Mega", null, FusionCorruption.types(pokemon), ChimeraOptions.mode(pokemon), BaseFusion.oneHp(pokemon)));
        }
        JsonObject entry = new JsonObject();
        entry.addProperty("target", targetId);
        if (mega.item() != null) {
            entry.addProperty("item", mega.item());
        }
        if (mega.move() != null) {
            entry.addProperty("move", mega.move());
        }
        entries.put(id, entry);
    }

    /**
     * Datos de especie para Showdown: los de la cabeza, con nombre, tipos y stats base de la fusión.
     *
     * @param megaPart si es la fusión ya megaevolucionada (la especie a la que cambia en combate), la parte que lo
     *                 está; null si no. Lleva su forma ("Mega", "Ultra"), para que Showdown la trate como tal (no se
     *                 puede teracristalizar...), y de la forma mega de esa parte las habilidades (al megaevolucionar,
     *                 Showdown pone la primera: Sequía, Impulso...) y la piedra (requiredItem, el mensaje)
     */
    /** @param customTypes the typing chosen in the Fusion Station, or null for the calculated one */
    private static String speciesJson(FormData head, FormData body, String id, FusionPart megaPart, String forme,
                                      List<ElementalType> customTypes, List<ElementalType> exactTypes,
                                      FusionMode mode, boolean oneHp) {
        JsonObject headJson = showdownJson(head);
        JsonObject bodyJson = showdownJson(body);

        JsonObject fused = headJson.deepCopy();
        JsonObject megaJson = megaPart == FusionPart.BODY ? bodyJson : headJson;
        REMOVED_FIELDS.forEach(fused::remove);
        fused.addProperty("name", id);
        fused.addProperty("baseSpecies", id);
        fused.addProperty("forme", megaPart != null ? forme : "");
        fused.addProperty("nfe", false);
        if (oneHp) {
            fused.addProperty("maxHP", 1);
        }
        if (megaPart != null) {
            if (megaJson.has("abilities")) {
                fused.add("abilities", megaJson.get("abilities").deepCopy());
            }
            JsonElement requiredItem = megaJson.get("requiredItem");
            if (requiredItem != null) {
                fused.add("requiredItem", requiredItem.deepCopy());
            }
        }

        JsonArray types = new JsonArray();
        // exactTypes: a MissingNo.-corrupted fusion is pure Glitch, no extra types (FusionCorruption.types)
        for (ElementalType type : exactTypes != null ? exactTypes : FusionCalculator.withExtraTypes(
                customTypes != null ? customTypes : FusionCalculator.types(head, body, mode), head, body)) {
            types.add(showdownTypeName(type, head, headJson, body, bodyJson));
        }
        fused.add("types", types);

        JsonObject baseStats = new JsonObject();
        for (Stat stat : FusionService.PERMANENT_STATS) {
            baseStats.addProperty(stat.getShowdownId(),
                    FusionCalculator.baseStat(head, body, stat,
                            FusionConfig.statBonusPercent(mode), mode));
        }
        fused.add("baseStats", baseStats);

        return fused.toString();
    }

    private static JsonObject showdownJson(FormData form) {
        return GSON.toJsonTree(new PokemonSpecies.ShowdownSpecies(form.getSpecies(), form)).getAsJsonObject();
    }

    /**
     * El nombre del tipo tal como lo escribe Cobblemon para Showdown ("Grass", "Fire"...).
     * Se copia de los datos de la cabeza o del cuerpo, que son de donde sale cada tipo de la fusión.
     */
    private static String showdownTypeName(ElementalType type, FormData head, JsonObject headJson,
                                           FormData body, JsonObject bodyJson) {
        String name = findTypeName(type, head, headJson);
        if (name == null) {
            name = findTypeName(type, body, bodyJson);
        }
        return name != null ? name : type.getName();
    }

    private static String findTypeName(ElementalType type, FormData form, JsonObject json) {
        JsonArray names = json.getAsJsonArray("types");
        int index = 0;
        for (ElementalType formType : form.getTypes()) {
            if (formType == type && names != null && index < names.size()) {
                return names.get(index).getAsString();
            }
            index++;
        }
        return null;
    }
}
