/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.fusion;

import de.nimmerland.chimera.genetics.ChimeraGenome;
import de.nimmerland.chimera.genetics.ChimeraGenomeStorage;

import com.cobblemon.mod.common.api.mark.Mark;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Lee y escribe los datos de fusión dentro del Pokémon visible.
 *
 * Cobblemon da a cada Pokémon un CompoundTag libre para mods (persistentData) que se guarda
 * con él en el equipo, el PC, los intercambios... y que también llega al cliente.
 *
 * persistentData
 *  └─ "fusionmon"
 *      ├─ "version": 2
 *      ├─ "head": Pokémon A completo, tal como era antes de fusionar (salvo si ha evolucionado como fusión)
 *      ├─ "body": Pokémon B completo, ídem
 *      ├─ "headSpecies" / "headForm": especie y forma de A (para calcular rápido, sin cargar A entero)
 *      ├─ "bodySpecies" / "bodyForm": especie y forma de B
 *      ├─ "bodyAspects": aspects de B (shiny, female, alolan...), para pintar la fusión con los colores
 *      │                 del cuerpo sin tener que cargarlo entero (ver FusionAspects)
 *      ├─ "bodyMega": forma temporal del cuerpo (Mega Showdown): "form" y "aspects" de esa forma, y "kind": "mega"
 *      │              (FusionMegas) o "item" (forma por objeto equipado: placas, máscaras..., FusionItemForms; sin
 *      │              "kind" es una mega, de antes de haber otras). Va encima de bodyForm/bodyAspects sin tocarlos ni
 *      │              tocar "body": al deshacerla se borra, y al separar el cuerpo sale en su forma normal
 *      └─ "startExperience": experiencia de la fusión al crearse (la ganada después se reparte al separar)
 *
 * Cada vez que cambian estos datos se llama a updateAspects(): Cobblemon vuelve a preguntar a FusionAspects
 * y envía los aspects nuevos al cliente.
 */
public final class FusionData {

    private static final String KEY = "fusionmon";
    private static final String VERSION = "version";
    private static final String HEAD = "head";
    private static final String BODY = "body";
    private static final String HEAD_SPECIES = "headSpecies";
    private static final String HEAD_FORM = "headForm";
    private static final String BODY_SPECIES = "bodySpecies";
    private static final String BODY_FORM = "bodyForm";
    private static final String BODY_ASPECTS = "bodyAspects";
    /** La capa de forma temporal del cuerpo (se llama así porque al principio solo eran megas). */
    private static final String BODY_MEGA = "bodyMega";
    private static final String MEGA_FORM = "form";
    private static final String MEGA_ASPECTS = "aspects";
    private static final String LAYER_KIND = "kind";
    private static final String KIND_MEGA = "mega";
    private static final String KIND_ITEM = "item";
    private static final String KIND_ULTRA = "ultra";
    /** Chimera: the body's Nimmermore Soulbond form (FusionSoulbond). */
    private static final String KIND_SOULBOND = "soulbond";
    private static final String START_EXPERIENCE = "startExperience";
    private static final int CURRENT_VERSION = 2;

    private FusionData() {
    }

    public static boolean isFusion(Pokemon pokemon) {
        // Cobblemon calcula stats mientras construye el Pokémon, antes de crear persistentData
        CompoundTag persistentData = pokemon.getPersistentData();
        return persistentData != null && persistentData.contains(KEY);
    }

    public static void write(Pokemon visible, Pokemon head, Pokemon body, RegistryAccess registryAccess) {
        CompoundTag data = new CompoundTag();
        data.putInt(VERSION, CURRENT_VERSION);
        putPart(data, FusionPart.HEAD, head, registryAccess);
        putPart(data, FusionPart.BODY, body, registryAccess);

        visible.getPersistentData().put(KEY, data);
        // Chimera: every new fusion gets its permanent genome (kept if it already has one)
        ChimeraGenomeStorage.ensure(visible, java.util.concurrent.ThreadLocalRandom.current());
        // Avisa a Cobblemon de que el Pokémon ha cambiado para que lo guarde
        visible.onChange(null);
        visible.updateAspects();
    }

    /** Sustituye una de las partes guardadas (p. ej. después de evolucionarla). */
    public static void writePart(Pokemon visible, FusionPart part, Pokemon pokemon, RegistryAccess registryAccess) {
        CompoundTag data = data(visible);
        putPart(data, part, pokemon, registryAccess);
        if (part == FusionPart.BODY) {
            // La mega era del cuerpo de antes (p. ej. antes de evolucionar)
            data.remove(BODY_MEGA);
        }
        visible.onChange(null);
        visible.updateAspects();
    }

    private static void putPart(CompoundTag data, FusionPart part, Pokemon pokemon, RegistryAccess registryAccess) {
        boolean head = part == FusionPart.HEAD;
        CompoundTag copy = pokemon.saveToNBT(registryAccess, new CompoundTag());
        // La copia nunca se anima: una animación de Mega Showdown a medias se quedaría en ella para siempre
        FusionMegas.clearFormChanging(copy.getCompound("PersistentData"));
        data.put(head ? HEAD : BODY, copy);
        data.putString(head ? HEAD_SPECIES : BODY_SPECIES, pokemon.getSpecies().getResourceIdentifier().toString());
        data.putString(head ? HEAD_FORM : BODY_FORM, pokemon.getForm().getName());
        if (!head) {
            // Los de la cabeza no hacen falta: el Pokémon visible ya es la cabeza y lleva los suyos
            data.put(BODY_ASPECTS, aspectList(pokemon));
        }
    }

    private static ListTag aspectList(Pokemon pokemon) {
        ListTag aspects = new ListTag();
        for (String aspect : pokemon.getAspects()) {
            aspects.add(StringTag.valueOf(aspect));
        }
        return aspects;
    }

    /**
     * Chimera: a saved Pokémon. Cobblemon's own loadFromNBT forgets that it was an alpha (it saves "Alpha" but doesn't
     * read it back this way), so separated alphas came out as normal ones.
     */
    public static Pokemon load(RegistryAccess registryAccess, CompoundTag tag) {
        Pokemon pokemon = Pokemon.Companion.loadFromNBT(registryAccess, tag);
        if (tag.getBoolean("Alpha") && !pokemon.isAlpha()) {
            Mark mark = pokemon.getActiveMark();
            pokemon.setAlpha(true);
            if (mark != null) {
                pokemon.setActiveMark(mark); // setAlpha shows the alpha mark; the player may have picked another
            }
        }
        return pokemon;
    }

    public static Pokemon readHead(Pokemon visible, RegistryAccess registryAccess) {
        return load(registryAccess, data(visible).getCompound(HEAD));
    }

    public static Pokemon readBody(Pokemon visible, RegistryAccess registryAccess) {
        return load(registryAccess, data(visible).getCompound(BODY));
    }

    /**
     * La especie guardada de una de las partes que ya no existe (p. ej. se ha quitado el mod que la añadía), o null.
     * Sin ella Cobblemon no puede volver a crear esa parte: readHead/readBody lanzarían una excepción.
     */
    public static String missingSpecies(Pokemon visible) {
        CompoundTag data = data(visible);
        for (String key : new String[]{HEAD_SPECIES, BODY_SPECIES}) {
            String id = data.getString(key);
            // Las fusiones de la versión 1 no guardaban la especie: no se puede comprobar sin leer la parte
            if (id.isEmpty()) {
                continue;
            }
            ResourceLocation speciesId = ResourceLocation.tryParse(id);
            if (speciesId == null || PokemonSpecies.getByIdentifier(speciesId) == null) {
                return id;
            }
        }
        return null;
    }

    /**
     * Forma guardada de la cabeza (la de cuando se fusionó), o null si no es una fusión (o es una fusión de la versión 1,
     * sin estos datos). Para tipos, stats y combate, activeHeadForm.
     */
    public static FormData headForm(Pokemon visible) {
        return form(visible, HEAD_SPECIES, HEAD_FORM);
    }

    /**
     * Forma de la cabeza tal como se ve ahora: la del Pokémon visible, que es la cabeza, si sigue siendo de su especie
     * (en mega o con una forma por objeto: placa de Arceus, Orbe Grisáceo...), y si no, la guardada. Así los tipos y los
     * stats siguen a la cabeza como bodyForm sigue al cuerpo (antes una placa en la cabeza no cambiaba el tipo).
     */
    public static FormData activeHeadForm(Pokemon visible) {
        FormData stored = headForm(visible);
        if (stored == null) {
            return null;
        }
        FormData current = visible.getForm();
        return current.getSpecies().getResourceIdentifier().equals(stored.getSpecies().getResourceIdentifier())
                ? current : stored;
    }

    /**
     * Forma del cuerpo tal como se ve ahora: la temporal si la tiene (mega o por objeto; así la usan stats, tipos,
     * modelo y tamaño).
     */
    public static FormData bodyForm(Pokemon visible) {
        FormData form = form(visible, BODY_SPECIES, BODY_FORM);
        if (form != null && isFusion(visible) && data(visible).contains(BODY_MEGA)) {
            return form.getSpecies().getFormByName(data(visible).getCompound(BODY_MEGA).getString(MEGA_FORM));
        }
        return form;
    }

    public static boolean hasBodyMega(Pokemon visible) {
        return KIND_MEGA.equals(layerKind(visible));
    }

    public static boolean hasBodyItemForm(Pokemon visible) {
        return KIND_ITEM.equals(layerKind(visible));
    }

    /** Si el cuerpo está en Ultraexplosión (Necrozma, ver FusionUltra). */
    public static boolean hasBodyUltra(Pokemon visible) {
        return KIND_ULTRA.equals(layerKind(visible));
    }

    /** Chimera: whether the body is in its Soulbond form (FusionSoulbond). */
    public static boolean hasBodySoulbond(Pokemon visible) {
        return KIND_SOULBOND.equals(layerKind(visible));
    }

    /** Si el cuerpo tiene alguna forma temporal encima (mega, objeto, Ultraexplosión). */
    public static boolean hasBodyLayer(Pokemon visible) {
        return layerKind(visible) != null;
    }

    /** "mega", "item", "ultra" o null si el cuerpo no tiene forma temporal. */
    private static String layerKind(Pokemon visible) {
        if (!isFusion(visible) || !data(visible).contains(BODY_MEGA)) {
            return null;
        }
        String kind = data(visible).getCompound(BODY_MEGA).getString(LAYER_KIND);
        return kind.isEmpty() ? KIND_MEGA : kind;
    }

    /** Pone encima del cuerpo la forma y los aspects de megaBody (una copia del cuerpo ya megaevolucionada). */
    public static void setBodyMega(Pokemon visible, Pokemon megaBody) {
        setBodyLayer(visible, megaBody, KIND_MEGA);
    }

    /** Lo mismo con una forma por objeto equipado (una copia del cuerpo ya cambiada). */
    public static void setBodyItemForm(Pokemon visible, Pokemon formBody) {
        setBodyLayer(visible, formBody, KIND_ITEM);
    }

    /** Lo mismo con la Ultraexplosión de Necrozma (una copia del cuerpo ya en forma Ultra). */
    public static void setBodyUltra(Pokemon visible, Pokemon ultraBody) {
        setBodyLayer(visible, ultraBody, KIND_ULTRA);
    }

    /** Chimera: the body's Soulbond form (a copy of the body already transformed). */
    public static void setBodySoulbond(Pokemon visible, Pokemon soulbondBody) {
        setBodyLayer(visible, soulbondBody, KIND_SOULBOND);
    }

    /** Chimera: takes the body's Soulbond form off. True if it had it. */
    public static boolean clearBodySoulbond(Pokemon visible) {
        return hasBodySoulbond(visible) && clearBodyLayer(visible);
    }

    private static void setBodyLayer(Pokemon visible, Pokemon formBody, String kind) {
        CompoundTag layer = new CompoundTag();
        layer.putString(MEGA_FORM, formBody.getForm().getName());
        layer.put(MEGA_ASPECTS, aspectList(formBody));
        layer.putString(LAYER_KIND, kind);
        data(visible).put(BODY_MEGA, layer);
        visible.onChange(null);
        visible.updateAspects();
    }

    /** Quita la mega del cuerpo. True si la tenía. */
    public static boolean clearBodyMega(Pokemon visible) {
        return hasBodyMega(visible) && clearBodyLayer(visible);
    }

    /** Quita la forma por objeto del cuerpo. True si la tenía. */
    public static boolean clearBodyItemForm(Pokemon visible) {
        return hasBodyItemForm(visible) && clearBodyLayer(visible);
    }

    /** Quita la Ultraexplosión del cuerpo. True si la tenía. */
    public static boolean clearBodyUltra(Pokemon visible) {
        return hasBodyUltra(visible) && clearBodyLayer(visible);
    }

    private static boolean clearBodyLayer(Pokemon visible) {
        data(visible).remove(BODY_MEGA);
        visible.onChange(null);
        visible.updateAspects();
        return true;
    }

    /** Guarda la experiencia con la que nace la fusión, para saber al separarla cuánta ha ganado. */
    public static void markStartExperience(Pokemon visible) {
        data(visible).putInt(START_EXPERIENCE, visible.getExperience());
        visible.onChange(null);
    }

    /** Chimera: the same with a given value (a converted fusion that had already earned some). */
    public static void setStartExperience(Pokemon visible, int experience) {
        data(visible).putInt(START_EXPERIENCE, experience);
        visible.onChange(null);
    }

    /** Experiencia ganada como fusión (0 en fusiones antiguas que no guardaban el dato). */
    public static int experienceGained(Pokemon visible) {
        CompoundTag data = data(visible);
        if (!data.contains(START_EXPERIENCE)) {
            return 0;
        }
        return Math.max(0, visible.getExperience() - data.getInt(START_EXPERIENCE));
    }

    /** Aspects del cuerpo, los de su forma temporal si la tiene (vacío en fusiones creadas antes de guardarlos). */
    public static Set<String> bodyAspects(Pokemon visible) {
        CompoundTag data = data(visible);
        ListTag list = data.contains(BODY_MEGA)
                ? data.getCompound(BODY_MEGA).getList(MEGA_ASPECTS, Tag.TAG_STRING)
                : data.getList(BODY_ASPECTS, Tag.TAG_STRING);
        Set<String> aspects = new HashSet<>();
        for (Tag tag : list) {
            aspects.add(tag.getAsString());
        }
        return aspects;
    }

    public static void clear(Pokemon visible) {
        visible.getPersistentData().remove(KEY);
        ChimeraGenomeStorage.clear(visible);
        de.nimmerland.chimera.genetics.ChimeraOptions.clear(visible);
        visible.onChange(null);
        visible.updateAspects();
    }

    private static FormData form(Pokemon visible, String speciesKey, String formKey) {
        if (!isFusion(visible)) {
            return null;
        }

        CompoundTag data = data(visible);
        String speciesName = data.getString(speciesKey);
        String formName = data.getString(formKey);
        // v0.7.0 performance pass: types, names, hitboxes and evolutions ask for the parts' forms many times per
        // tick. The answer is kept per fusion data tag (by identity, weakly) and checked against the saved names, so
        // an evolved part (new names) is looked up again; a datapack reload clears it (clearFormCache).
        int slot = speciesKey.equals(HEAD_SPECIES) ? 0 : 1;
        FormCache[] cached = FORM_CACHE.get(data);
        if (cached != null && cached[slot] != null && cached[slot].species().equals(speciesName)
                && cached[slot].form().equals(formName)) {
            return cached[slot].result();
        }

        FormData result = null;
        ResourceLocation speciesId = ResourceLocation.tryParse(speciesName);
        Species species = speciesId == null ? null : PokemonSpecies.getByIdentifier(speciesId);
        if (species != null) {
            result = species.getFormByName(formName);
        }
        if (cached == null) {
            cached = new FormCache[2];
            FORM_CACHE.put(data, cached);
        }
        cached[slot] = new FormCache(speciesName, formName, result);
        return result;
    }

    private record FormCache(String species, String form, FormData result) {
    }

    /** Fusion data tag (by identity, weak) -> its head and body forms. Server and client threads both read it. */
    private static final java.util.concurrent.ConcurrentMap<CompoundTag, FormCache[]> FORM_CACHE =
            new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /**
     * What a fusion's derived answers depend on, as object references (FusionFacts compares them with ==): the
     * fusion data tag, its saved part names, the temporary body layer, the Lab options and the visible form. Every
     * change to a fusion replaces at least one of these objects.
     */
    static Object[] signature(Pokemon visible, String optionsKey) {
        CompoundTag persistent = visible.getPersistentData();
        CompoundTag data = persistent.getCompound(KEY);
        return new Object[] {data, data.get(HEAD_SPECIES), data.get(HEAD_FORM), data.get(BODY_SPECIES),
                data.get(BODY_FORM), data.get(BODY_MEGA), persistent.get(optionsKey), visible.getForm()};
    }

    /** The saved species ids of head and body ("" for fusions saved before they were stored). */
    public static String[] partSpeciesIds(Pokemon visible) {
        CompoundTag data = visible.getPersistentData().getCompound(KEY);
        return new String[] {data.getString(HEAD_SPECIES), data.getString(BODY_SPECIES)};
    }

    /** Chimera: the ids of the two saved parts (null for a part saved without one). */
    public static UUID[] partIds(Pokemon visible) {
        CompoundTag data = data(visible);
        return new UUID[] {idOf(data.getCompound(HEAD)), idOf(data.getCompound(BODY))};
    }

    private static UUID idOf(CompoundTag part) {
        return part.hasUUID("UUID") ? part.getUUID("UUID") : null;
    }

    /** True while {@link #signature} would give the same references again; allocates nothing. */
    static boolean sameSignature(Pokemon visible, String optionsKey, Object[] s) {
        CompoundTag persistent = visible.getPersistentData();
        if (persistent.get(KEY) != s[0] || persistent.get(optionsKey) != s[6] || visible.getForm() != s[7]) {
            return false;
        }
        CompoundTag data = (CompoundTag) s[0];
        return data.get(HEAD_SPECIES) == s[1] && data.get(HEAD_FORM) == s[2] && data.get(BODY_SPECIES) == s[3]
                && data.get(BODY_FORM) == s[4] && data.get(BODY_MEGA) == s[5];
    }

    /** Species can change on a datapack reload (server) or a new server (client): forget the looked-up forms. */
    public static void clearFormCache() {
        FORM_CACHE.clear();
        FusionFacts.clear();
    }

    private static CompoundTag data(Pokemon visible) {
        return visible.getPersistentData().getCompound(KEY);
    }
}
