/*
 * NIMM Chimera - model compatibility scan. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client;

import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.VaryingModelRepository;
import de.nimmerland.chimera.client.model.ChimeraAnatomy;
import de.nimmerland.chimera.client.model.FusionGraft;
import de.nimmerland.chimera.platform.Platform;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * /chimera scan: checks every loaded Pokémon model (Cobblemon, addons, datapack and resource pack mons) and lists
 * the ones whose head can't be found, i.e. the ones that only fuse as colours until they get a fix file.
 * Client-only and on demand: nothing runs unless someone types the command.
 */
public final class ChimeraScan {

    private ChimeraScan() {
    }

    public static Component run() {
        Map<String, String> results = new TreeMap<>();
        FloatingState state = new FloatingState();
        int errors = 0;
        for (ResourceLocation species : new ArrayList<>(VaryingModelRepository.INSTANCE.getVariations().keySet())) {
            try {
                PosableModel model = VaryingModelRepository.INSTANCE.getPoser(species, state);
                results.put(species.toString(), FusionGraft.scanModel(species.getPath(), model));
            } catch (RuntimeException e) {
                results.put(species.toString(), "error: " + e.getClass().getSimpleName());
                errors++;
            }
        }
        List<String> colours = new ArrayList<>();
        int full = 0;
        int whole = 0;
        for (Map.Entry<String, String> entry : results.entrySet()) {
            switch (entry.getValue()) {
                case "full" -> full++;
                case "whole" -> whole++;
                default -> colours.add(entry.getKey() + "  (" + entry.getValue() + ")");
            }
        }

        StringBuilder report = new StringBuilder();
        report.append("NIMM Chimera model scan\n");
        report.append(results.size()).append(" models: ").append(full).append(" full graft, ").append(whole)
                .append(" body-is-head (grafted whole), ").append(colours.size()).append(" colours only\n");
        report.append(ChimeraAnatomy.species().size()).append(" fix files loaded\n\n");
        report.append("== Colours only: add assets/<ns>/chimera_anatomy/<species>.json with \"head_bone\" ==\n");
        colours.forEach(line -> report.append(line).append('\n'));
        report.append("\n== All models ==\n");
        results.forEach((species, result) -> report.append(species).append(": ").append(result).append('\n'));

        Path file = Platform.gameDir().resolve("nimm_chimera").resolve("scan.txt");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, report, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return Component.literal("Chimera scan done, but the report couldn't be written: " + e.getMessage());
        }
        return Component.literal("Chimera scan: " + results.size() + " models, " + full + " full, " + whole
                + " whole, " + colours.size() + " colours only" + (errors > 0 ? ", " + errors + " errors" : "")
                + ". List: nimm_chimera/scan.txt");
    }
}
