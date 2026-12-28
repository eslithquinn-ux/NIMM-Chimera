/*
 * NIMM Chimera - Soulbond (Nimmermore) for fusions. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.fusion;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.abilities.Abilities;
import com.cobblemon.mod.common.api.abilities.AbilityTemplate;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.Set;

/**
 * Nimmermore's Soulbond on fusions: whichever part is a Soulbond mon can transform, and the fusion keeps its fused
 * look (like megas: a head transforms in place, a body gets a body layer, see FusionData.setBodySoulbond).
 * Nimmermore keeps everything else (friendship, battle button, Soul Evolution effect, timing, revert); it asks
 * Chimera through its Soulbond hook. Nothing here runs unless Nimmermore asks, and nothing ticks.
 */
public final class FusionSoulbond {

    public static final String NAMESPACE = "nimmermore";
    public static final String LABEL = "dreambond";
    public static final String ASPECT = "nimmermore-dreambound";
    private static final String ABILITY = "dreambound";
    /** The fusion's ability before it transformed (persistentData), given back on revert. */
    private static final String OLD_ABILITY = "nimm_chimera_soulbond_ability";

    public enum Part { HEAD, BODY }

    private FusionSoulbond() {
    }

    /** A species Nimmermore lets Soulbond: its namespace, the dreambond label and a form with the Soulbond aspect. */
    public static boolean canSoulbond(Species species) {
        return species != null && NAMESPACE.equals(species.getResourceIdentifier().getNamespace())
                && species.getLabels().contains(LABEL) && soulbondForm(species) != null;
    }

    public static FormData soulbondForm(Species species) {
        for (FormData form : species.getForms()) {
            if (form.getAspects().contains(ASPECT)) {
                return form;
            }
        }
        return null;
    }

    /** The part that transforms (the head first if both can), or null if neither part is a Soulbond mon. */
    public static Part part(Pokemon fused) {
        if (!FusionData.isFusion(fused)) {
            return null;
        }
        FormData head = FusionData.headForm(fused);
        if (head != null && canSoulbond(head.getSpecies())) {
            return Part.HEAD;
        }
        FormData body = FusionData.bodyForm(fused);
        return body != null && canSoulbond(body.getSpecies()) ? Part.BODY : null;
    }

    /**
     * Cheap and works on both sides: read from the aspects only (clients may not have the fusion data). A transformed
     * head carries the Soulbond aspect itself, a transformed body carries it as a body aspect.
     */
    /** Client fallback: the head species, or the body species named in the "fusionmon-body-<name>" aspect. */
    private static boolean partFromAspects(Pokemon fused) {
        Set<String> aspects = fused.getAspects();
        if (!aspects.contains(FusionAspects.FUSION)) {
            return false;
        }
        if (canSoulbond(fused.getSpecies())) {
            return true;
        }
        for (String aspect : aspects) {
            if (aspect.startsWith(FusionAspects.BODY_SPECIES_PREFIX)) {
                ResourceLocation id = ResourceLocation.tryBuild(NAMESPACE,
                        aspect.substring(FusionAspects.BODY_SPECIES_PREFIX.length()));
                return id != null && canSoulbond(PokemonSpecies.getByIdentifier(id));
            }
        }
        return false;
    }

    public static boolean isAwakened(Pokemon fused) {
        Set<String> aspects = fused.getAspects();
        return aspects.contains(FusionAspects.FUSION) && (aspects.contains(ASPECT)
                || aspects.contains(FusionAspects.BODY_ASPECT_PREFIX + ASPECT));
    }

    /** The Showdown species of the transformed fusion (registered by FusionShowdown), or null if it can't. */
    public static String showdownForm(Pokemon fused) {
        if (!FusionData.isFusion(fused)) {
            // A client copy without the fusion data (entities): Nimmermore's client only needs "not null" there
            // (Soulbond battle icon, interaction wheel), so recognise the parts from the aspects
            return partFromAspects(fused) ? "chimera_client" : null;
        }
        Part part = part(fused);
        FormData head = FusionData.activeHeadForm(fused);
        FormData body = FusionData.bodyForm(fused);
        if (part == null || head == null || body == null) {
            return null;
        }
        if (part == Part.HEAD) {
            head = soulbondForm(head.getSpecies());
        } else {
            body = soulbondForm(body.getSpecies());
        }
        return head != null && body != null ? FusionShowdown.speciesId(head, body) + FusionShowdown.modeSuffix(fused)
                : null;
    }

    /** Transforms the right part and gives the fusion the Dreambound ability. True if it really changed. */
    public static boolean apply(Pokemon fused, RegistryAccess registryAccess) {
        Part part = part(fused);
        AbilityTemplate dreambound = Abilities.get(ABILITY);
        if (part == null || isAwakened(fused) || dreambound == null) {
            return false;
        }
        String oldAbility = fused.getAbility().getName();
        boolean changed = part == Part.HEAD ? applyHead(fused) : applyBody(fused, registryAccess);
        if (!changed) {
            return false;
        }
        fused.getPersistentData().putString(OLD_ABILITY, oldAbility);
        fused.updateAbility(dreambound.create(true, Priority.NORMAL));
        return true;
    }

    private static boolean applyHead(Pokemon fused) {
        Set<String> forced = new HashSet<>(fused.getForcedAspects());
        forced.add(ASPECT);
        fused.setForcedAspects(forced);
        fused.updateAspects();
        fused.updateForm();
        if (fused.getForm().getAspects().contains(ASPECT)) {
            return true;
        }
        // Didn't take: leave it untouched
        forced.remove(ASPECT);
        fused.setForcedAspects(forced);
        fused.updateAspects();
        fused.updateForm();
        return false;
    }

    private static boolean applyBody(Pokemon fused, RegistryAccess registryAccess) {
        Pokemon body = FusionData.readBody(fused, registryAccess);
        Set<String> forced = new HashSet<>(body.getForcedAspects());
        forced.add(ASPECT);
        body.setForcedAspects(forced);
        body.updateAspects();
        body.updateForm();
        if (!body.getForm().getAspects().contains(ASPECT)) {
            return false;
        }
        FusionData.setBodySoulbond(fused, body);
        return true;
    }

    /** Back to normal, ability included. True if it was transformed. */
    public static boolean revert(Pokemon fused) {
        Part part = part(fused);
        if (part == null) {
            return false;
        }
        boolean changed;
        if (part == Part.BODY) {
            changed = FusionData.clearBodySoulbond(fused);
        } else {
            Set<String> forced = new HashSet<>(fused.getForcedAspects());
            changed = forced.remove(ASPECT);
            if (changed) {
                fused.setForcedAspects(forced);
                fused.updateAspects();
                fused.updateForm();
            }
        }
        String oldAbility = fused.getPersistentData().getString(OLD_ABILITY);
        fused.getPersistentData().remove(OLD_ABILITY);
        AbilityTemplate template = oldAbility.isEmpty() ? null : Abilities.get(oldAbility);
        if (changed && template != null) {
            fused.updateAbility(template.create(true, Priority.NORMAL));
        }
        return changed;
    }
}
