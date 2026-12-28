/*
 * NIMM Chimera - the rules of a Base Fusion. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.fusion;

import com.cobblemon.mod.common.api.pokemon.experience.ExperienceGroup;
import com.cobblemon.mod.common.api.pokemon.stats.Stat;
import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.api.types.ElementalTypes;
import com.cobblemon.mod.common.api.moves.BenchedMove;
import com.cobblemon.mod.common.api.moves.Move;
import com.cobblemon.mod.common.api.moves.MoveTemplate;
import com.cobblemon.mod.common.pokemon.Pokemon;
import de.nimmerland.chimera.genetics.ChimeraOptions;
import de.nimmerland.chimera.genetics.FusionMode;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * Es (2026-12-28): a Base Fusion works "exactly how Project Fusion worked". The BODY is the Pokémon that goes on living:
 * its level, IVs, EVs, moves, friendship, ball and Tera type stay. The HEAD gives its colours and most of the HP and the
 * special stats. The player picks whose ability and nature it gets; shiny or alpha if one of the two is.
 *
 * Only called when something is fused, separated or converted, never per tick.
 */
public final class BaseFusion {

    /** Base Fusions made with these rules (or converted with them) carry this in their options. */
    private static final String RULES = "bodyRules";
    private static final String CHECKED = "checked";
    private static final int MAX_EVS = 510;
    private static final int MAX_EV = 252;

    private BaseFusion() {
    }

    // ---- What it is made of ----

    /** Two thirds of one part and one third of the other, each rounded down on its own; never below 1. */
    static int baseStat(int strong, int weak) {
        return Math.max(1, 2 * strong / 3 + weak / 3);
    }

    /**
     * First type from the head (its second one for a Normal/Flying head, so a bird stays Flying), the other from the
     * body: its second type, or its first if it has only one or both would be the same.
     */
    static <T> List<T> types(T head1, T head2, T body1, T body2, T normal, T flying) {
        T first = normal.equals(head1) && flying.equals(head2) ? head2 : head1;
        T second = body2 != null ? body2 : body1;
        if (second.equals(first)) {
            second = body1;
        }
        return second.equals(first) ? List.of(first) : List.of(first, second);
    }

    static List<ElementalType> types(ElementalType head1, ElementalType head2, ElementalType body1,
                                               ElementalType body2) {
        return types(head1, head2, body1, body2, ElementalTypes.NORMAL, ElementalTypes.FLYING);
    }

    /** The first half of the head's name and the last half of the body's, six letters each at most. */
    static String name(String head, String body) {
        String start = head.substring(0, Math.min(6, (head.length() + 1) / 2));
        String end = body.substring(Math.max(body.length() / 2, body.length() - 6));
        return start + end.toLowerCase(Locale.ROOT);
    }

    /** Wonder Guard on a Base Fusion comes with a single HP, like on Shedinja itself (as in Project Fusion). */
    static boolean oneHp(Pokemon fusion) {
        return isWonderGuard(fusion.getAbility().getName()) && ChimeraOptions.mode(fusion) == FusionMode.BASE;
    }

    static boolean isWonderGuard(String ability) {
        return ability != null && ability.replace("_", "").equalsIgnoreCase("wonderguard");
    }

    // ---- Fusing ----

    /** True for a Base Fusion whose body is the one that goes on living (all since 0.10.0). */
    static boolean followsBody(Pokemon fusion) {
        return ChimeraOptions.mode(fusion) == FusionMode.BASE
                && fusion.getPersistentData().getCompound(ChimeraOptions.KEY).getBoolean(RULES);
    }

    /** Call after ChimeraOptions.write, which starts a new tag. */
    public static void markRules(Pokemon fusion) {
        fusion.getPersistentData().getCompound(ChimeraOptions.KEY).putBoolean(RULES, true);
    }

    /**
     * The visible Pokémon (the head) goes on as "living": the body when fusing, or the old fusion when converting one
     * from Project Fusion. Moves it had before go to the bench (FusionService.addMovesToBench).
     */
    public static void continueAs(Pokemon visible, Pokemon living) {
        setLevelLike(visible, living);
        for (Stat stat : FusionService.PERMANENT_STATS) {
            visible.getIvs().set(stat, living.getIvs().getOrDefault(stat));
        }
        // Bottle caps: the same stats stay trained
        visible.getIvs().getHyperTrainedIVs().clear();
        living.getIvs().getHyperTrainedIVs().forEach(visible.getIvs()::setHyperTrainedIV);
        // To zero first: Cobblemon refuses a value that would go over 510 together
        for (Stat stat : FusionService.PERMANENT_STATS) {
            visible.getEvs().set(stat, 0);
        }
        for (Stat stat : FusionService.PERMANENT_STATS) {
            visible.getEvs().set(stat, living.getEvs().getOrDefault(stat));
        }
        visible.getMoveSet().copyFrom(living.getMoveSet());
        visible.setFriendship(living.getFriendship(), false);
        visible.setCaughtBall(living.getCaughtBall());
        visible.setTeraType(living.getTeraType());
        visible.setCosmeticItem(living.getCosmeticItem().copy());
    }

    /** Same level and as far to the next one, also if the two species level up at a different speed. */
    private static void setLevelLike(Pokemon visible, Pokemon living) {
        int level = living.getLevel();
        visible.setLevel(level);
        int from = experienceAt(living, level);
        int to = experienceAt(living, level + 1);
        int ownFrom = experienceAt(visible, level);
        int ownTo = experienceAt(visible, level + 1);
        if (to > from && ownTo > ownFrom && living.getExperience() > from) {
            double share = Math.min(1, (double) (living.getExperience() - from) / (to - from));
            int experience = Math.min(ownTo - 1, ownFrom + (int) (share * (ownTo - ownFrom)));
            visible.setExperienceAndUpdateLevel(Math.max(visible.getExperience(), experience));
        }
    }

    private static int experienceAt(Pokemon pokemon, int level) {
        ExperienceGroup group = pokemon.getExperienceGroup();
        return group.getExperience(level);
    }

    /** Shiny if one of the two is, alpha if one of the two is. */
    static boolean inheritLooks(Pokemon fusion, Pokemon head, Pokemon body) {
        boolean changed = false;
        if (!fusion.getShiny() && (head.getShiny() || body.getShiny())) {
            fusion.setShiny(true);
            changed = true;
        }
        if (!fusion.isAlpha() && (head.isAlpha() || body.isAlpha())) {
            fusion.setAlpha(true);
            changed = true;
        }
        return changed;
    }

    // ---- Separating ----

    /** The experience earned together is shared: half each, an odd point goes to the body. */
    static int headShare(int earned) {
        return earned / 2;
    }

    static int bodyShare(int earned) {
        return earned - earned / 2;
    }

    /** A cosmetic item given to (or taken from) the fusion goes with the part that goes on living. */
    static void carryCosmetic(Pokemon fused, Pokemon head, Pokemon body) {
        (followsBody(fused) ? body : head).setCosmeticItem(fused.getCosmeticItem().copy());
    }

    // ---- Older Base Fusions ----

    /**
     * Base Fusions from before 0.10.0 took the average of both parts and lost the shiny or alpha look of one. Once per
     * fusion: the look comes back, and each stat is at least as good as the body's. Nothing ever gets worse.
     */
    static boolean improveOld(Pokemon fusion, Pokemon head, Pokemon body) {
        boolean changed = inheritLooks(fusion, head, body);
        CompoundTag options = fusion.getPersistentData().getCompound(ChimeraOptions.KEY);
        if (options.getBoolean(CHECKED)) {
            return changed;
        }
        for (Stat stat : FusionService.PERMANENT_STATS) {
            int iv = body.getIvs().getOrDefault(stat);
            if (iv > fusion.getIvs().getOrDefault(stat)) {
                fusion.getIvs().set(stat, iv);
            }
        }
        int own = 0;
        int bodys = 0;
        for (Stat stat : FusionService.PERMANENT_STATS) {
            own += fusion.getEvs().getOrDefault(stat);
            bodys += body.getEvs().getOrDefault(stat);
        }
        if (bodys > own && bodys <= MAX_EVS) {
            setEvs(fusion, stat -> body.getEvs().getOrDefault(stat));
        }
        options.putBoolean(CHECKED, true);
        fusion.onChange(null);
        return true;
    }

    static void setEvs(Pokemon fusion, ToIntFunction<Stat> values) {
        int[] wanted = new int[FusionService.PERMANENT_STATS.size()];
        int i = 0;
        for (Stat stat : FusionService.PERMANENT_STATS) {
            wanted[i++] = values.applyAsInt(stat);
        }
        for (Stat stat : FusionService.PERMANENT_STATS) {
            fusion.getEvs().set(stat, 0);
        }
        i = 0;
        int left = MAX_EVS;
        for (Stat stat : FusionService.PERMANENT_STATS) {
            int value = Math.clamp(wanted[i++], 0, Math.min(MAX_EV, left));
            fusion.getEvs().set(stat, value);
            left -= value;
        }
    }

    /** What the fusion trained since it was made with the old average rule, added to what it should have had. */
    public static void addTrainingSince(Pokemon better, Pokemon current, Pokemon head, Pokemon body) {
        setEvs(better, stat -> better.getEvs().getOrDefault(stat) + Math.max(0, current.getEvs().getOrDefault(stat)
                - (head.getEvs().getOrDefault(stat) + body.getEvs().getOrDefault(stat)) / 2));
    }

    /** Uses the moves "current" knows now; what "better" knew or had on its bench can still be picked. */
    public static void useMovesOf(Pokemon better, Pokemon current) {
        List<Move> before = List.copyOf(better.getMoveSet().getMoves());
        addMoves(better, current);
        better.getMoveSet().copyFrom(current.getMoveSet());
        Set<MoveTemplate> known = new HashSet<>(better.getAllAccessibleMoves());
        known.addAll(FusionMoves.templates(better.getMoveSet()));
        for (Move move : before) {
            if (known.add(move.getTemplate())) {
                better.getBenchedMoves().add(new BenchedMove(move.getTemplate(), move.getRaisedPpStages()));
            }
        }
    }

    /** Moves of "from" (known or on the bench) that "to" can't use yet go to its bench. */
    public static void addMoves(Pokemon to, Pokemon from) {
        Set<MoveTemplate> known =
                new HashSet<>(to.getAllAccessibleMoves());
        known.addAll(FusionMoves.templates(to.getMoveSet()));
        List<BenchedMove> missing = new ArrayList<>();
        for (Move move : from.getMoveSet().getMoves()) {
            if (known.add(move.getTemplate())) {
                missing.add(new BenchedMove(move.getTemplate(), move.getRaisedPpStages()));
            }
        }
        for (BenchedMove move : from.getBenchedMoves()) {
            if (known.add(move.getMoveTemplate())) {
                missing.add(move);
            }
        }
        to.getBenchedMoves().addAll(missing);
    }
}
