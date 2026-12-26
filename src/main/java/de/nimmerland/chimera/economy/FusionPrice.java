/*
 * NIMM Chimera - fusion prices. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.economy;

import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import de.nimmerland.chimera.Chimera;
import de.nimmerland.chimera.genetics.ChimeraGenome;
import de.nimmerland.chimera.genetics.FusionMode;
import de.nimmerland.chimera.platform.Platform;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * What a fusion costs in Poké dollars (Es: "very very expensive", up to millions for strong mons; creative is free).
 * Every number is in config/nimm_chimera_prices.json. Computed only when a pair is previewed or fused.
 */
public final class FusionPrice {

    private static final String FILE_NAME = "nimm_chimera_prices.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Config file. Defaults are Claude's picks, tuned to make fusing a big late-game money sink. */
    public static final class Prices {
        String _comment = "Fusion prices in Poke dollars (CobbleDollars). Each tier has its own band (baseMin..baseMax,"
                + " chimeraMin..chimeraMax, chaosMin..chaosMax). Where a pair lands inside its band: strength = base x"
                + " level x stats x every bonus that applies (legendary, shiny, rarity for Chimera/Chaos...), and"
                + " strength / strengthForMax is the share of the band (strengthForMax or more = the band's max)."
                + " Creative mode is free. Separating is free, except a fusion with MissingNo. (corruptedSeparate,"
                + " Es: 1 million for each split). refusePercent: share of the fusion's price that"
                + " re-fusing costs.";
        long baseMin = 0;
        long baseMax = 100_000;
        long chimeraMin = 100_000;
        long chimeraMax = 500_000;
        long chaosMin = 500_000;
        long chaosMax = 1_000_000;
        /** The strength (see _comment) that reaches the top of a band. */
        double strengthForMax = 1_000_000;
        long base = 5_000;
        /** Multiplier per average level: 1 + level / levelDivisor (level 100 = x5 with 25). */
        double levelDivisor = 25;
        /** Stats multiplier: (fused base stat total / statsReference) ^ statsPower. */
        double statsReference = 400;
        double statsPower = 2;
        double legendary = 4;
        double mythical = 4;
        double ultraBeast = 3;
        double paradox = 3;
        double shiny = 2;
        /** Exclusive Nimmerland typings (Glitch, Soul, Stellar) on either part. */
        double exclusiveType = 3;
        List<String> exclusiveTypes = List.of("glitch", "soul", "stellar");
        double chimeraCommon = 1;
        double chimeraUncommon = 1.5;
        double chimeraRare = 2.5;
        double chimeraEpic = 4;
        double chimeraLegendary = 8;
        int refusePercent = 50;
        /** Es (2026-12-26): a MissingNo.-corrupted fusion "can be split but its expensive 1 mil for each split". */
        long corruptedSeparate = 1_000_000;
    }

    private static Prices prices = new Prices();

    private FusionPrice() {
    }

    public static void load() {
        Path path = Platform.configDir().resolve(FILE_NAME);
        try {
            if (Files.exists(path)) {
                try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    Prices read = GSON.fromJson(reader, Prices.class);
                    if (read != null) {
                        prices = read;
                    }
                }
            }
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                GSON.toJson(prices, writer);
            }
        } catch (Exception e) {
            Chimera.LOGGER.error("Chimera: couldn't read {}, using default prices", path, e);
            prices = new Prices();
        }
    }

    /** The price to fuse head + body in this mode (genome: the Chimera genome the pair gets, or null). */
    public static long fuse(Pokemon head, Pokemon body, int fusedStatTotal, FusionMode mode, ChimeraGenome genome) {
        Prices p = prices;
        double level = (head.getLevel() + body.getLevel()) / 2.0;
        double price = p.base * (1 + level / Math.max(1, p.levelDivisor))
                * Math.pow(Math.max(1, fusedStatTotal) / Math.max(1, p.statsReference), p.statsPower);
        price *= partBonus(head) * partBonus(body);
        if (head.getShiny() || body.getShiny()) {
            price *= p.shiny;
        }
        if (hasExclusive(head) || hasExclusive(body)) {
            price *= p.exclusiveType;
        }
        if (mode.genetic() && genome != null) {
            price *= switch (genome.rarity()) {
                case COMMON -> p.chimeraCommon;
                case UNCOMMON -> p.chimeraUncommon;
                case RARE -> p.chimeraRare;
                case EPIC -> p.chimeraEpic;
                case LEGENDARY -> p.chimeraLegendary;
            };
        }
        return inBand(price, mode, p);
    }

    /**
     * Es (2026-12-25): set price bands per tier, "can vary in between that range": Base 0-100k, Chimera 100k-500k,
     * Chaos 500k-1M (all in the config). The strength picks the spot inside the band.
     */
    static long inBand(double strength, FusionMode mode, Prices p) {
        long min = switch (mode) {
            case BASE -> p.baseMin;
            case CHIMERA -> p.chimeraMin;
            case CHAOS -> p.chaosMin;
        };
        long max = switch (mode) {
            case BASE -> p.baseMax;
            case CHIMERA -> p.chimeraMax;
            case CHAOS -> p.chaosMax;
        };
        if (max < min) {
            max = min;
        }
        double share = Math.clamp(strength / Math.max(1, p.strengthForMax), 0, 1);
        return Math.min(max, Math.max(min, round(min + share * (max - min))));
    }

    /** Es, 2026-12-25: "unfusing should always be free". */
    public static long separate(long fusionPrice) {
        return 0;
    }

    /** Separating a fusion: free, but 1,000,000 (corruptedSeparate) when MissingNo. corrupted it. */
    public static long separate(boolean corrupted) {
        return corrupted ? Math.max(0, prices.corruptedSeparate) : 0;
    }

    public static long refuse(long fusionPrice) {
        return round(fusionPrice * prices.refusePercent / 100.0);
    }

    /** Rounded to a clean number (to 100, or to 1,000 above 100,000). */
    private static long round(double price) {
        long step = price >= 100_000 ? 1_000 : 100;
        return Math.round(price / step) * step;
    }

    /** 1234567 -> "1,234,567". */
    public static String format(long price) {
        return price == Long.MAX_VALUE ? "\u221e" : String.format(java.util.Locale.ROOT, "%,d", price);
    }

    private static double partBonus(Pokemon pokemon) {
        Prices p = prices;
        Set<String> labels = pokemon.getSpecies().getLabels();
        double bonus = 1;
        if (labels.contains("legendary")) {
            bonus *= p.legendary;
        }
        if (labels.contains("mythical")) {
            bonus *= p.mythical;
        }
        if (labels.contains("ultra_beast")) {
            bonus *= p.ultraBeast;
        }
        if (labels.contains("paradox")) {
            bonus *= p.paradox;
        }
        return bonus;
    }

    private static boolean hasExclusive(Pokemon pokemon) {
        FormData form = pokemon.getForm();
        for (ElementalType type : form.getTypes()) {
            if (prices.exclusiveTypes.contains(type.getName().toLowerCase(java.util.Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }
}
