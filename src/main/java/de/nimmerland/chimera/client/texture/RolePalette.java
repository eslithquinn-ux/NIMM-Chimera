/*
 * NIMM Chimera - colours by role, for the Darkzor look. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.texture;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Es (2026-12-26, showing Infinite Fusion's hand-made "Darkzor", Scizor + Darkrai): "i would really love more like
 * this", made by the mod on its own. What makes such a fusion read as both Pokémon is that colours swap by ROLE, not
 * by brightness: the base's main colour takes the donor's main colour, its accent the donor's accent, and so on, each
 * keeping its own light and shade; and small bright spots (eyes, gems, claw spots) take the donor's eye colour.
 *
 * How: each texture's colours are grouped into "materials" (one hue family each, plus one group for greys if they are
 * a real part of the Pokémon). Materials are ranked by area; the base's n-th material takes the donor's n-th. Inside a
 * material every shade keeps its place on the dark-to-light ramp (so shading stays where it was). "Sparks" are small,
 * strongly coloured materials (under 1.5 % of the texture): eyes, gems, glowing spots; the base's sparks take the
 * donor's most saturated spark. Near-black outlines and near-white shines are never touched.
 *
 * Pure Java on ARGB pixels (no Minecraft classes), testable outside the game. Used for Chimera Fusions (tier 2);
 * Base Fusions keep Project Fusion's brightness palette (FusionPalette).
 */
public final class RolePalette {

    private static final double MIN_LIGHTNESS = 0.08;
    private static final double MAX_LIGHTNESS = 0.94;
    private static final double MIN_SATURATION = 0.22;
    private static final double HUE_FAMILY = 28;
    private static final double SPARK_SHARE = 0.015;
    private static final double SPARK_SATURATION = 0.5;
    private static final double MIN_SHARE = 0.004;
    private static final double GREY_WEIGHT = 0.6;

    private RolePalette() {
    }

    private static final class Material {
        final boolean grey;
        final double hue;
        final List<int[]> shades = new ArrayList<>(); // {rgb, count}
        int count;
        double maxSaturation;

        Material(boolean grey, double hue) {
            this.grey = grey;
            this.hue = hue;
        }

        /** Shades dark to light, each with its stretch [start, end) of the ramp. */
        List<double[]> ramp() {
            List<int[]> sorted = new ArrayList<>(shades);
            sorted.sort(Comparator.comparingDouble(s -> hsl(s[0])[2]));
            List<double[]> ramp = new ArrayList<>();
            int done = 0;
            for (int[] shade : sorted) {
                ramp.add(new double[] {shade[0], (double) done / count, (double) (done + shade[1]) / count});
                done += shade[1];
            }
            return ramp;
        }
    }

    public static int[] recolor(int[] base, int[] donor) {
        int[] result = base.clone();
        List<Material> baseMaterials = materials(base);
        List<Material> donorMaterials = materials(donor);
        if (baseMaterials.isEmpty() || donorMaterials.isEmpty()) {
            return result;
        }
        int baseTotal = opaque(base);
        int donorTotal = opaque(donor);
        List<Material> baseBody = new ArrayList<>();
        List<Material> baseSparks = new ArrayList<>();
        split(baseMaterials, baseTotal, baseBody, baseSparks);
        List<Material> donorBody = new ArrayList<>();
        List<Material> donorSparks = new ArrayList<>();
        split(donorMaterials, donorTotal, donorBody, donorSparks);
        if (donorBody.isEmpty()) {
            donorBody.addAll(donorSparks);
        }
        if (donorBody.isEmpty()) {
            return result;
        }

        Map<Integer, Integer> mapping = new HashMap<>();
        for (int i = 0; i < baseBody.size(); i++) {
            map(baseBody.get(i), donorBody.get(i % donorBody.size()), mapping);
        }
        Material eye = null;
        for (Material spark : donorSparks) {
            if (eye == null || spark.maxSaturation > eye.maxSaturation) {
                eye = spark;
            }
        }
        if (eye == null) {
            eye = donorBody.get(Math.min(1, donorBody.size() - 1));
        }
        for (Material spark : baseSparks) {
            map(spark, eye, mapping);
        }

        for (int i = 0; i < result.length; i++) {
            int alpha = result[i] >>> 24;
            if (alpha == 0) {
                continue;
            }
            Integer rgb = mapping.get(result[i] & 0xFFFFFF);
            if (rgb != null) {
                result[i] = alpha << 24 | rgb;
            }
        }
        return result;
    }

    private static void map(Material from, Material to, Map<Integer, Integer> mapping) {
        List<double[]> target = to.ramp();
        for (double[] shade : from.ramp()) {
            double middle = (shade[1] + shade[2]) / 2;
            int rgb = (int) target.get(target.size() - 1)[0];
            for (double[] t : target) {
                if (middle < t[2]) {
                    rgb = (int) t[0];
                    break;
                }
            }
            mapping.put((int) shade[0], rgb);
        }
    }

    private static void split(List<Material> materials, int total, List<Material> body, List<Material> sparks) {
        for (Material material : materials) {
            double share = (double) material.count / Math.max(1, total);
            if (!material.grey && share < SPARK_SHARE && material.maxSaturation > SPARK_SATURATION) {
                sparks.add(material);
            } else if (share >= MIN_SHARE) {
                body.add(material);
            }
        }
        // greys count a bit less: a Pokémon reads by its colours (Lucario is blue, even with much black), unless the
        // grey clearly is its main colour (Umbreon, Darkrai)
        body.sort((a, b) -> Double.compare(weight(b), weight(a)));
    }

    private static double weight(Material material) {
        return material.grey ? material.count * GREY_WEIGHT : material.count;
    }

    private static int opaque(int[] pixels) {
        int n = 0;
        for (int pixel : pixels) {
            if (pixel >>> 24 >= 128) {
                n++;
            }
        }
        return n;
    }

    private static List<Material> materials(int[] pixels) {
        Map<Integer, Integer> counts = new HashMap<>();
        for (int pixel : pixels) {
            if (pixel >>> 24 >= 128) {
                counts.merge(pixel & 0xFFFFFF, 1, Integer::sum);
            }
        }
        List<Map.Entry<Integer, Integer>> entries = new ArrayList<>(counts.entrySet());
        // biggest colours first, so each hue family is centred on its main colour; ties by value (same on every PC)
        entries.sort((a, b) -> a.getValue().equals(b.getValue()) ? Integer.compare(a.getKey(), b.getKey())
                : Integer.compare(b.getValue(), a.getValue()));
        List<Material> materials = new ArrayList<>();
        Material grey = null;
        for (Map.Entry<Integer, Integer> entry : entries) {
            double[] hsl = hsl(entry.getKey());
            if (hsl[2] < MIN_LIGHTNESS || hsl[2] > MAX_LIGHTNESS) {
                continue;
            }
            Material target = null;
            if (hsl[1] < MIN_SATURATION) {
                if (grey == null) {
                    grey = new Material(true, 0);
                    materials.add(grey);
                }
                target = grey;
            } else {
                for (Material material : materials) {
                    if (!material.grey) {
                        double d = Math.abs(hsl[0] - material.hue);
                        if (Math.min(d, 360 - d) < HUE_FAMILY) {
                            target = material;
                            break;
                        }
                    }
                }
                if (target == null) {
                    target = new Material(false, hsl[0]);
                    materials.add(target);
                }
            }
            target.shades.add(new int[] {entry.getKey(), entry.getValue()});
            target.count += entry.getValue();
            target.maxSaturation = Math.max(target.maxSaturation, hsl[1]);
        }
        return materials;
    }

    /** {hue 0..360, saturation 0..1, lightness 0..1} */
    static double[] hsl(int rgb) {
        double r = ((rgb >> 16) & 0xFF) / 255.0;
        double g = ((rgb >> 8) & 0xFF) / 255.0;
        double b = (rgb & 0xFF) / 255.0;
        double max = Math.max(r, Math.max(g, b));
        double min = Math.min(r, Math.min(g, b));
        double l = (max + min) / 2;
        double d = max - min;
        if (d == 0) {
            return new double[] {0, 0, l};
        }
        double s = d / (1 - Math.abs(2 * l - 1));
        double h;
        if (max == r) {
            h = 60 * (((g - b) / d) % 6);
        } else if (max == g) {
            h = 60 * ((b - r) / d + 2);
        } else {
            h = 60 * ((r - g) / d + 4);
        }
        return new double[] {h < 0 ? h + 360 : h, Math.min(1, s), l};
    }
}
