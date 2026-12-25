/*
 * NIMM Chimera - Project Fusion switch-over. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.compat.pf;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import de.nimmerland.chimera.Chimera;
import de.nimmerland.chimera.platform.Platform;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What every Project Fusion id becomes once its jar is gone (Es, 2026-12-25: PF fusers become Chimera Labs, ores and
 * everything else become vanilla). Ids only, no PF code. Written to config/nimm_chimera_pf_replacements.json on first
 * start, so server owners can change a line; read once at startup (aliases are fixed before any world loads).
 */
public final class PfReplacements {

    public static final String PF = "cobblemon_project_fusion";
    private static final String FILE_NAME = "nimm_chimera_pf_replacements.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Blocks (also used for their block items when "items" has no line). */
    public static final Map<String, String> BLOCKS = new LinkedHashMap<>();
    /** Items that aren't blocks. */
    public static final Map<String, String> ITEMS = new LinkedHashMap<>();
    public static final Map<String, String> FLUIDS = new LinkedHashMap<>();

    static {
        // Machines: the fuser and the chamber get Chimera's own converters (contents are kept)
        BLOCKS.put("fuser", "nimm_chimera:pf_fuser");
        BLOCKS.put("mutation_chamber", "nimm_chimera:pf_mutation_chamber");
        BLOCKS.put("fluid_tank", "minecraft:glass");
        BLOCKS.put("fluid_pipe", "minecraft:iron_bars");
        // Ores
        BLOCKS.put("chimerite_ore", "minecraft:stone");
        BLOCKS.put("deepslate_chimerite_ore", "minecraft:deepslate");
        BLOCKS.put("splicestone_chimerite_ore", "minecraft:stone");
        BLOCKS.put("genomite_ore", "minecraft:stone");
        BLOCKS.put("chimerite_block", "minecraft:diamond_block");
        BLOCKS.put("raw_chimerite_block", "minecraft:raw_iron_block");
        // Splicestone family
        BLOCKS.put("splicestone", "minecraft:stone");
        BLOCKS.put("cobbled_splicestone", "minecraft:cobblestone");
        BLOCKS.put("cobbled_splicestone_slab", "minecraft:cobblestone_slab");
        BLOCKS.put("cobbled_splicestone_stairs", "minecraft:cobblestone_stairs");
        BLOCKS.put("cobbled_splicestone_wall", "minecraft:cobblestone_wall");
        BLOCKS.put("polished_splicestone", "minecraft:polished_andesite");
        BLOCKS.put("polished_splicestone_slab", "minecraft:polished_andesite_slab");
        BLOCKS.put("polished_splicestone_stairs", "minecraft:polished_andesite_stairs");
        BLOCKS.put("polished_splicestone_wall", "minecraft:andesite_wall");
        BLOCKS.put("splicestone_bricks", "minecraft:stone_bricks");
        BLOCKS.put("splicestone_brick_slab", "minecraft:stone_brick_slab");
        BLOCKS.put("splicestone_brick_stairs", "minecraft:stone_brick_stairs");
        BLOCKS.put("splicestone_brick_wall", "minecraft:stone_brick_wall");
        BLOCKS.put("cracked_splicestone_bricks", "minecraft:cracked_stone_bricks");
        BLOCKS.put("chiseled_splicestone", "minecraft:chiseled_stone_bricks");
        BLOCKS.put("splicestone_tiles", "minecraft:deepslate_tiles");
        BLOCKS.put("splicestone_tile_slab", "minecraft:deepslate_tile_slab");
        BLOCKS.put("splicestone_tile_stairs", "minecraft:deepslate_tile_stairs");
        BLOCKS.put("splicestone_tile_wall", "minecraft:deepslate_tile_wall");
        BLOCKS.put("cracked_splicestone_tiles", "minecraft:cracked_deepslate_tiles");
        // Nature and liquids
        BLOCKS.put("mutagenic_terrain", "minecraft:grass_block");
        BLOCKS.put("shining_mutagenic_terrain", "minecraft:moss_block");
        BLOCKS.put("helix_bloom", "minecraft:allium");
        BLOCKS.put("genetic_fluid", "minecraft:water");
        BLOCKS.put("shining_fluid", "minecraft:water");

        ITEMS.put("fuser", "nimm_chimera:chimera_lab");
        ITEMS.put("mutation_chamber", "minecraft:barrel");
        ITEMS.put("chimerite_ore", "minecraft:stone");
        ITEMS.put("deepslate_chimerite_ore", "minecraft:deepslate");
        ITEMS.put("splicestone_chimerite_ore", "minecraft:stone");
        ITEMS.put("genomite_ore", "minecraft:stone");
        ITEMS.put("chimerite_ingot", "minecraft:diamond");
        ITEMS.put("chimerite_nugget", "minecraft:iron_nugget");
        ITEMS.put("raw_chimerite", "minecraft:raw_iron");
        ITEMS.put("chimerite_upgrade_smithing_template", "minecraft:diamond");
        for (String tool : new String[] {"sword", "pickaxe", "axe", "shovel", "hoe", "helmet", "chestplate",
                "leggings", "boots"}) {
            ITEMS.put("chimerite_" + tool, "minecraft:netherite_" + tool);
        }
        ITEMS.put("genomite", "minecraft:amethyst_shard");
        ITEMS.put("morph_crystal", "minecraft:echo_shard");
        ITEMS.put("nucleotide", "minecraft:glowstone_dust");
        ITEMS.put("dna_helix", "minecraft:amethyst_shard");
        ITEMS.put("golden_helix", "minecraft:gold_ingot");
        ITEMS.put("fusion_ball", "nimm_chimera:chimera_ball");
        ITEMS.put("fusion_dex", "minecraft:book");
        ITEMS.put("genetics_encyclopedia", "minecraft:book");
        ITEMS.put("genetic_fluid_bucket", "minecraft:water_bucket");
        ITEMS.put("shining_fluid_bucket", "minecraft:water_bucket");

        FLUIDS.put("genetic_fluid", "minecraft:water");
        FLUIDS.put("flowing_genetic_fluid", "minecraft:flowing_water");
        FLUIDS.put("shining_fluid", "minecraft:water");
        FLUIDS.put("flowing_shining_fluid", "minecraft:flowing_water");
    }

    private PfReplacements() {
    }

    /** The item a PF block item becomes: its own line, or the block's. */
    public static String itemFor(String block) {
        String item = ITEMS.get(block);
        if (item != null) {
            return item;
        }
        String target = BLOCKS.get(block);
        return target == null || target.startsWith("nimm_chimera:pf_") || target.equals("minecraft:water")
                ? null : target;
    }

    private static final class File {
        String _comment = "What each Project Fusion id becomes once Project Fusion is removed (only used when it is"
                + " NOT installed). Ids without a namespace are cobblemon_project_fusion ids. Changes apply on the"
                + " next server start; a block or item that already turned into its replacement stays that way.";
        Map<String, String> blocks;
        Map<String, String> items;
        Map<String, String> fluids;
    }

    public static void load() {
        Path path = Platform.configDir().resolve(FILE_NAME);
        try {
            if (Files.exists(path)) {
                try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    File file = GSON.fromJson(reader, new TypeToken<File>() { }.getType());
                    if (file != null) {
                        merge(BLOCKS, file.blocks);
                        merge(ITEMS, file.items);
                        merge(FLUIDS, file.fluids);
                    }
                }
            }
            File out = new File();
            out.blocks = BLOCKS;
            out.items = ITEMS;
            out.fluids = FLUIDS;
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                GSON.toJson(out, writer);
            }
        } catch (Exception e) {
            Chimera.LOGGER.error("Chimera: couldn't read {}, using the built-in Project Fusion list", path, e);
        }
    }

    private static void merge(Map<String, String> into, Map<String, String> from) {
        if (from != null) {
            from.forEach((key, value) -> {
                if (key != null && value != null && !key.isBlank() && !value.isBlank()) {
                    into.put(key, value);
                }
            });
        }
    }
}
