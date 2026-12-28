/*
 * NIMM Chimera - colours of a Base Fusion. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.texture;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Es (2026-12-28): a Base Fusion looks like the fusions players knew from Project Fusion: the whole base wears the
 * donor's colours, cleanly, area by area. FusionPalette (by brightness, greys left alone) made patches: Smeargle's
 * beige body counts as grey, so half of it stayed beige next to Spectrier's purple.
 *
 * How:
 * <ol>
 * <li>Each texture's colours are gathered into materials: shades of one colour, light to dark (OKLab, where equal steps
 * look equal; brightness counts less than hue). White, grey and beige are materials like any other.</li>
 * <li>Every base material gets one donor material. The biggest gets the donor's biggest; the rest fill up the donor's
 * other colours in proportion, each choosing the one closest in brightness.</li>
 * <li>Every shade keeps its place between the darkest and lightest shade of its material, so the shading stays.</li>
 * <li>Small near-black and near-white spots (outlines, pupils, teeth) stay as they are.</li>
 * </ol>
 *
 * What counts is how much of the model a pixel covers ({@code use}, from ModelTexels), so unused corners of a picture
 * don't matter. Pure Java on ARGB pixels, made once per pair and cached (FusionTextures).
 */
public final class BasePalette {

    /** Colours closer than this (brightness counts BRIGHTNESS) are shades of one material. */
    private static final double SAME_MATERIAL = 0.06;
    private static final double BRIGHTNESS = 0.25;
    /** A donor material below this share is a detail, not a colour the fusion should wear. */
    private static final double DONOR_SHARE = 0.03;
    /** Outlines, pupils, teeth: tiny, colourless and very dark or very light. */
    private static final double DETAIL_SHARE = 0.035;
    private static final double DETAIL_CHROMA = 0.03;
    private static final double BLACK = 0.14;
    private static final int MAX_COLOURS = 512;
    /** How much a strong colour counts over a dull one when the donor's main colour is picked (Lucario is blue). */
    private static final double VIVID = 5;
    /** Choosing a donor colour: not wearing more of it than the donor does, and a similar strength of colour. */
    private static final double FILL = 0.6;
    private static final double STRENGTH = 1.5;
    /** Small bright colours of the donor that shouldn't get lost (see accents). */
    private static final double ACCENT_SHARE = 0.005;
    private static final double ACCENT_CHROMA = 0.08;
    private static final double ACCENT_APART = 0.09;
    private static final double ACCENT_BASE_SHARE = 0.08;

    private BasePalette() {
    }

    /** One group of shades. shades: {L, a, b, weight, rgb key}, dark to light. */
    private static final class Material {
        final List<double[]> shades = new ArrayList<>();
        double weight;
        double l;
        double a;
        double b;

        void add(double[] shade) {
            shades.add(shade);
            double w = weight + shade[3];
            l = (l * weight + shade[0] * shade[3]) / w;
            a = (a * weight + shade[1] * shade[3]) / w;
            b = (b * weight + shade[2] * shade[3]) / w;
            weight = w;
        }

        double chroma() {
            return Math.hypot(a, b);
        }

        double distance(Material other) {
            double dl = (l - other.l) * BRIGHTNESS;
            return Math.sqrt(dl * dl + (a - other.a) * (a - other.a) + (b - other.b) * (b - other.b));
        }
    }

    /**
     * @param base     the base's pixels (ARGB)
     * @param baseUse  how much of the model each pixel covers, or null if unknown (all pixels count the same)
     * @param donor    the donor's pixels (ARGB)
     * @param donorUse the same for the donor
     */
    public static int[] recolor(int[] base, float[] baseUse, int[] donor, float[] donorUse) {
        int[] result = base.clone();
        List<Material> from = materials(base, baseUse);
        List<Material> to = materials(donor, donorUse);
        from.removeIf(material -> isDetail(material, true));
        List<Material> worn = new ArrayList<>(to);
        worn.removeIf(material -> material.weight < DONOR_SHARE || isDetail(material, false));
        if (worn.isEmpty() && !to.isEmpty()) {
            worn.add(to.get(0));
        }
        if (from.isEmpty() || worn.isEmpty()) {
            return result;
        }
        Material[] match = match(from, worn);
        accents(from, to, worn, match);
        Map<Integer, Integer> mapping = new HashMap<>();
        for (int i = 0; i < from.size(); i++) {
            dress(from.get(i), match[i], offset(from, match, i), mapping);
        }
        for (int i = 0; i < result.length; i++) {
            Integer rgb = mapping.get(result[i] & 0xFFFFFF);
            if (rgb != null && result[i] >>> 24 != 0) {
                result[i] = result[i] & 0xFF000000 | rgb;
            }
        }
        return result;
    }

    /** Which donor material each base material wears (from and to: biggest first). */
    private static Material[] match(List<Material> from, List<Material> to) {
        double fromTotal = from.stream().mapToDouble(m -> m.weight).sum();
        double toTotal = to.stream().mapToDouble(m -> m.weight).sum();
        double[] room = new double[to.size()];
        for (int j = 0; j < room.length; j++) {
            room[j] = to.get(j).weight / toTotal;
        }
        int main = 0;
        for (int j = 1; j < room.length; j++) {
            if (telling(to.get(j)) > telling(to.get(main))) {
                main = j;
            }
        }
        Material[] match = new Material[from.size()];
        for (int i = 0; i < match.length; i++) {
            Material material = from.get(i);
            double share = material.weight / fromTotal;
            int best = main;
            double bestScore = Double.MAX_VALUE;
            for (int j = 0; j < room.length && i > 0; j++) {
                // how much of this material would be more than the donor has of that colour
                double overflow = Math.max(0, share - Math.max(0, room[j])) / share;
                double score = overflow * FILL + Math.abs(material.l - to.get(j).l)
                        + Math.abs(material.chroma() - to.get(j).chroma()) * STRENGTH;
                if (score < bestScore) {
                    bestScore = score;
                    best = j;
                }
            }
            match[i] = to.get(best);
            room[best] -= share;
        }
        return match;
    }

    /**
     * The donor's small bright colours (Rayquaza's yellow rings, Togekiss's red) go on the base's small bright colours,
     * each once, so they aren't lost.
     */
    private static void accents(List<Material> from, List<Material> to, List<Material> worn, Material[] match) {
        List<Material> accents = new ArrayList<>();
        for (Material material : to) {
            if (material.weight >= ACCENT_SHARE && material.chroma() >= ACCENT_CHROMA && !worn.contains(material)
                    && worn.stream().allMatch(other -> other.distance(material) > ACCENT_APART)
                    && accents.stream().allMatch(other -> other.distance(material) > ACCENT_APART)) {
                accents.add(material);
            }
        }
        for (int i = 1; i < match.length && !accents.isEmpty(); i++) {
            Material material = from.get(i);
            if (material.weight < ACCENT_BASE_SHARE && material.chroma() >= ACCENT_CHROMA) {
                accents.sort(Comparator.comparingDouble(accent -> accent.distance(material)));
                match[i] = accents.remove(0);
            }
        }
    }

    private static double telling(Material material) {
        return material.weight * (1 + VIVID * material.chroma());
    }

    /**
     * Two base materials in the same donor colour stay apart: the smaller one a little lighter or darker, the way
     * they differed before.
     */
    private static double offset(List<Material> from, Material[] match, int index) {
        for (int i = 0; i < index; i++) {
            if (match[i] == match[index]) {
                double difference = from.get(index).l - from.get(i).l;
                return Math.signum(difference) * Math.min(0.16, Math.max(0.05, Math.abs(difference) * 0.55));
            }
        }
        return 0;
    }

    private static void dress(Material from, Material to, double offset, Map<Integer, Integer> mapping) {
        double done = 0;
        for (double[] shade : from.shades) {
            double place = (done + shade[3] / 2) / from.weight;
            done += shade[3];
            double[] lab = at(to, place);
            double l = Math.max(0.04, Math.min(0.98, lab[0] + offset));
            mapping.put((int) shade[4], rgb(l, lab[1], lab[2]));
        }
    }

    /** The donor's colour at this place (0 = darkest shade, 1 = lightest), blended between neighbouring shades. */
    private static double[] at(Material material, double place) {
        double done = 0;
        double[] before = null;
        double beforeAt = 0;
        for (double[] shade : material.shades) {
            double middle = (done + shade[3] / 2) / material.weight;
            done += shade[3];
            if (place <= middle) {
                if (before == null) {
                    return shade;
                }
                double t = (place - beforeAt) / Math.max(1e-9, middle - beforeAt);
                return new double[] {before[0] + (shade[0] - before[0]) * t, before[1] + (shade[1] - before[1]) * t,
                        before[2] + (shade[2] - before[2]) * t};
            }
            before = shade;
            beforeAt = middle;
        }
        return before;
    }

    private static boolean isDetail(Material material, boolean ofBase) {
        if (material.chroma() >= DETAIL_CHROMA) {
            return false;
        }
        return material.l < BLACK && (ofBase || material.weight < 0.25)
                || material.weight < DETAIL_SHARE && (material.l < 0.28 || material.l > 0.85);
    }

    /** The materials of a texture, biggest first; weights add up to 1. */
    private static List<Material> materials(int[] pixels, float[] use) {
        Map<Integer, double[]> weights = new HashMap<>();
        double total = 0;
        for (int i = 0; i < pixels.length; i++) {
            if (pixels[i] >>> 24 < 16) {
                continue;
            }
            // unused pixels count a little, so every colour of the picture gets a new one
            double weight = (use == null ? 1 : Math.min(use[i], 4) + 0.01) * (pixels[i] >>> 24) / 255.0;
            weights.computeIfAbsent(pixels[i] & 0xFFFFFF, key -> new double[1])[0] += weight;
            total += weight;
        }
        List<Material> materials = new ArrayList<>();
        List<double[]> colours = new ArrayList<>();
        for (Map.Entry<Integer, double[]> entry : weights.entrySet()) {
            double[] lab = lab(entry.getKey());
            colours.add(new double[] {lab[0], lab[1], lab[2], entry.getValue()[0] / total, entry.getKey()});
        }
        // biggest first; ties by value, so it's the same on every PC
        colours.sort(Comparator.<double[]>comparingDouble(c -> -c[3]).thenComparingDouble(c -> c[4]));
        for (int i = 0; i < colours.size(); i++) {
            Material single = new Material();
            single.add(colours.get(i));
            Material home = null;
            double nearest = i < MAX_COLOURS ? SAME_MATERIAL * 0.5 : Double.MAX_VALUE;
            for (Material material : materials) {
                double distance = material.distance(single);
                if (distance < nearest) {
                    nearest = distance;
                    home = material;
                }
            }
            if (home == null) {
                materials.add(single);
            } else {
                home.add(colours.get(i));
            }
        }
        while (merge(materials)) {
            // closest pair first, until all materials are clearly different colours
        }
        materials.sort(Comparator.comparingDouble(m -> -m.weight));
        for (Material material : materials) {
            material.shades.sort(Comparator.<double[]>comparingDouble(s -> s[0]).thenComparingDouble(s -> s[4]));
        }
        return materials;
    }

    private static boolean merge(List<Material> materials) {
        int first = -1;
        int second = -1;
        double nearest = SAME_MATERIAL;
        for (int i = 0; i < materials.size(); i++) {
            for (int j = i + 1; j < materials.size(); j++) {
                double distance = materials.get(i).distance(materials.get(j));
                if (distance < nearest) {
                    nearest = distance;
                    first = i;
                    second = j;
                }
            }
        }
        if (first < 0) {
            return false;
        }
        Material gone = materials.remove(second);
        gone.shades.forEach(materials.get(first)::add);
        return true;
    }

    // ---- OKLab (Björn Ottosson, public domain) ----

    private static final double[] LINEAR = new double[256];

    static {
        for (int i = 0; i < 256; i++) {
            double c = i / 255.0;
            LINEAR[i] = c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
        }
    }

    static double[] lab(int rgb) {
        double r = LINEAR[rgb >> 16 & 0xFF];
        double g = LINEAR[rgb >> 8 & 0xFF];
        double b = LINEAR[rgb & 0xFF];
        double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
        double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
        double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
        return new double[] {0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
                1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
                0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s};
    }

    static int rgb(double lightness, double a, double b) {
        double l = Math.pow(lightness + 0.3963377774 * a + 0.2158037573 * b, 3);
        double m = Math.pow(lightness - 0.1055613458 * a - 0.0638541728 * b, 3);
        double s = Math.pow(lightness - 0.0894841775 * a - 1.2914855480 * b, 3);
        return channel(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s) << 16
                | channel(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s) << 8
                | channel(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s);
    }

    private static int channel(double linear) {
        double c = Math.max(0, Math.min(1, linear));
        return (int) Math.round((c <= 0.0031308 ? c * 12.92 : 1.055 * Math.pow(c, 1 / 2.4) - 0.055) * 255);
    }
}
