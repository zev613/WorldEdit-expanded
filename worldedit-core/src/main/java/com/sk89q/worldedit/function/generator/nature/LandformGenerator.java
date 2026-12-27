/*
 * WorldEdit, a Minecraft world manipulation toolkit
 * Copyright (C) sk89q <http://www.sk89q.com>
 * Copyright (C) WorldEdit team and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.sk89q.worldedit.function.generator.nature;

import com.sk89q.worldedit.function.generator.shape.ShapeParameter;
import com.sk89q.worldedit.function.generator.shape.ShapeParameters;

import java.util.List;

/**
 * Mountains, mesas, floating islands and dune fields, made from a width, an optional height and a seed.
 */
public final class LandformGenerator {

    /**
     * The narrowest landform.
     */
    public static final int MIN_WIDTH = 5;

    /**
     * The widest landform.
     */
    public static final int MAX_WIDTH = 512;

    /**
     * The tallest landform.
     */
    public static final int MAX_HEIGHT = 384;

    private static final ShapeParameter HEIGHT = new ShapeParameter("height", 0, 0, MAX_HEIGHT,
        "the height in blocks (0 = in proportion to the width)").whole();

    private static final ShapeParameter ROUGHNESS = new ShapeParameter("roughness", 0.5, 0, 1,
        "0 smooth and regular to 1 rugged");

    /**
     * The mountain settings, in the order plain numbers fill them.
     */
    public static final List<ShapeParameter> MOUNTAIN = List.of(HEIGHT, ROUGHNESS, NatureMath.SEED);

    /**
     * The mesa settings, in the order plain numbers fill them.
     */
    public static final List<ShapeParameter> MESA = List.of(HEIGHT,
        new ShapeParameter("terraces", 3, 1, 12, "the number of cliffs, one above the other").whole(),
        ROUGHNESS, NatureMath.SEED);

    /**
     * The island settings, in the order plain numbers fill them.
     */
    public static final List<ShapeParameter> ISLAND = List.of(HEIGHT,
        new ShapeParameter("hills", 0.5, 0, 1, "0 flat top to 1 hilly top"),
        ROUGHNESS, NatureMath.SEED);

    /**
     * The dune settings, in the order plain numbers fill them.
     */
    public static final List<ShapeParameter> DUNES = List.of(HEIGHT,
        new ShapeParameter("spacing", 0, 0, 256, "blocks from one crest to the next (0 = in proportion to the height)"),
        new ShapeParameter("direction", 90, 0, 360,
            "where the wind blows to, in degrees clockwise from north; the steep sides face that way"),
        NatureMath.SEED);

    private LandformGenerator() {
    }

    /**
     * A height between 0 and 1 for a position.
     */
    @FunctionalInterface
    private interface Profile {
        double at(int x, int z);
    }

    private static int height(ShapeParameters parameters, int fallback) {
        int height = parameters.getInt("height");
        return Math.min(MAX_HEIGHT, height == 0 ? fallback : height);
    }

    private static void checkWidth(int width) {
        if (width < MIN_WIDTH || width > MAX_WIDTH) {
            throw new IllegalArgumentException("The width must be between " + MIN_WIDTH + " and " + MAX_WIDTH);
        }
    }

    /**
     * How far inside an irregular outline a position is: 1 in the middle, 0 at the edge, negative outside.
     */
    private static Profile outline(int width, double roughness, long seed) {
        SeededNoise noise = new SeededNoise(seed, 11, 1.3, 3);
        double radius = width / 2.0;
        // with an even width the middle is between two blocks
        double shift = width % 2 == 0 ? 0.5 : 0;
        return (x, z) -> {
            double ux = (x + shift) / radius;
            double uz = (z + shift) / radius;
            double r = Math.hypot(ux, uz);
            if (r >= 1) {
                return -1;
            }
            if (r < 1e-9) {
                return 1;
            }
            // the same for every position in one direction, so the outline never folds over itself
            double edge = 1 - 0.45 * roughness * noise.unit(ux / r, 0, uz / r);
            return 1 - r / edge;
        };
    }

    /**
     * Work out a profile everywhere, scaled so its highest point is exactly 1.
     */
    private static double[][] normalized(int width, Profile profile) {
        int min = -(width / 2);
        double[][] values = new double[width][width];
        double highest = 0;
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < width; z++) {
                values[x][z] = profile.at(x + min, z + min);
                highest = Math.max(highest, values[x][z]);
            }
        }
        if (highest > 0) {
            for (double[] row : values) {
                for (int z = 0; z < width; z++) {
                    row[z] = Math.max(0, row[z] / highest);
                }
            }
        }
        return values;
    }

    /**
     * Generate a landform that stands on the placement position.
     */
    private static LandformModel standing(int width, int height, Profile profile) {
        LandformModel model = new LandformModel(width, true);
        double[][] values = normalized(width, profile);
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < width; z++) {
                int blocks = (int) Math.round(values[x][z] * height);
                model.setColumn(x + model.getMin(), z + model.getMin(), 0, blocks - 1);
            }
        }
        model.keepLargestPiece();
        return model;
    }

    /**
     * Generate a mountain: a single peak with ridges and gullies. Without a height it is half as tall as wide.
     *
     * @param width the blocks across
     * @param parameters the {@link #MOUNTAIN} settings
     * @param seed the seed
     * @return the model
     */
    public static LandformModel mountain(int width, ShapeParameters parameters, long seed) {
        checkWidth(width);
        double roughness = parameters.get("roughness");
        Profile outline = outline(width, roughness, seed);
        SeededNoise ridges = new SeededNoise(seed, 12, 2.2, 4);
        double radius = width / 2.0;
        return standing(width, height(parameters, Math.max(2, width / 2)), (x, z) -> {
            double inside = outline.at(x, z);
            if (inside <= 0) {
                return 0;
            }
            // even slopes, easing off a little at the foot and the peak
            double slope = 0.6 * inside + 0.4 * smooth(inside);
            double ridge = 1 - Math.abs(ridges.signed(x / radius, 0, z / radius));
            // the gullies fade out at the peak, so there is always one clear summit
            double gullies = roughness * Math.min(1, 1.3 * (1 - inside));
            return slope * (1 - 0.7 * gullies * (1 - ridge * ridge));
        });
    }

    /**
     * Generate a mesa: a flat top above stepped cliffs. Without a height it is a third as tall as wide.
     *
     * @param width the blocks across
     * @param parameters the {@link #MESA} settings
     * @param seed the seed
     * @return the model
     */
    public static LandformModel mesa(int width, ShapeParameters parameters, long seed) {
        checkWidth(width);
        double roughness = parameters.get("roughness");
        int terraces = parameters.getInt("terraces");
        Profile outline = outline(width, roughness, seed);
        SeededNoise detail = new SeededNoise(seed, 13, 3.5, 3);
        double radius = width / 2.0;
        return standing(width, height(parameters, Math.max(2, width / 3)), (x, z) -> {
            double inside = outline.at(x, z);
            if (inside <= 0) {
                return 0;
            }
            double bump = detail.signed(x / radius, 0, z / radius);
            // the outer 40% is terraces: a cliff, then a ledge, then the next cliff
            double step = Math.max(1e-6, inside / 0.4 + 0.2 * roughness * bump) * terraces;
            if (step >= terraces) {
                return 1;
            }
            double level = Math.floor(step);
            return (level + Math.min(1, (step - level) / 0.35)) / terraces;
        });
    }

    /**
     * Generate a floating island: a rolling top at the feet of whoever stands on the placement position,
     * tapering to a rocky point below. Without a height it is half as tall as wide.
     *
     * @param width the blocks across
     * @param parameters the {@link #ISLAND} settings
     * @param seed the seed
     * @return the model
     */
    public static LandformModel island(int width, ShapeParameters parameters, long seed) {
        checkWidth(width);
        double roughness = parameters.get("roughness");
        int height = height(parameters, Math.max(2, width / 2));
        int hillHeight = (int) Math.round(height * 0.3 * parameters.get("hills"));
        int depth = Math.max(1, height - hillHeight);
        Profile outline = outline(width, roughness, seed);
        SeededNoise hills = new SeededNoise(seed, 14, 1.6, 3);
        SeededNoise rocks = new SeededNoise(seed, 15, 3.2, 4);
        double radius = width / 2.0;
        double[][] top = normalized(width, (x, z) -> {
            double inside = Math.max(0, outline.at(x, z));
            return Math.min(1, inside * 2) * hills.unit(x / radius, 0, z / radius);
        });
        double[][] below = normalized(width, (x, z) -> {
            double inside = Math.max(0, outline.at(x, z));
            double spikes = 1 - Math.abs(rocks.signed(x / radius, 0, z / radius));
            return Math.pow(inside, 0.8) * (1 - 0.6 * roughness * (1 - spikes));
        });
        LandformModel model = new LandformModel(width, false);
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < width; z++) {
                if (outline.at(x + model.getMin(), z + model.getMin()) > 0) {
                    model.setColumn(x + model.getMin(), z + model.getMin(),
                        -Math.max(1, (int) Math.round(below[x][z] * depth)),
                        (int) Math.round(top[x][z] * hillHeight) - 1);
                }
            }
        }
        model.keepLargestPiece();
        return model;
    }

    /**
     * Generate a field of dunes: wavy ridges with a long gentle side and a short steep one, fading out
     * towards the edge.
     *
     * @param width the blocks across
     * @param parameters the {@link #DUNES} settings
     * @param seed the seed
     * @return the model
     */
    public static LandformModel dunes(int width, ShapeParameters parameters, long seed) {
        checkWidth(width);
        int height = height(parameters, Math.max(3, width / 16));
        double spacing = parameters.get("spacing");
        // six times the height gives the steep side the 34 degree slope of loose sand
        double length = spacing > 0 ? Math.max(2, spacing) : Math.max(8, 6.0 * height);
        double angle = Math.toRadians(parameters.get("direction"));
        double windX = Math.sin(angle);
        double windZ = -Math.cos(angle);
        Profile outline = outline(width, 0.4, seed);
        SeededNoise bends = new SeededNoise(seed, 16, 1, 2);
        SeededNoise sizes = new SeededNoise(seed, 17, 1, 2);
        return standing(width, height, (x, z) -> {
            double inside = outline.at(x, z);
            if (inside <= 0) {
                return 0;
            }
            double along = x * windX + z * windZ;
            double across = z * windX - x * windZ;
            double phase = along / length + 1.2 * bends.unit(across / (length * 2.5), 0, along / (length * 6));
            phase -= Math.floor(phase);
            double ridge = phase < 0.75 ? smooth(phase / 0.75) : (1 - phase) / 0.25;
            double size = 0.5 + 0.5 * sizes.unit(across / (length * 2), 5, along / (length * 2));
            // a thin sheet of sand joins the dunes together
            return Math.min(1, inside * 5) * (0.5 / height + ridge * size) + 0.5 / height;
        });
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }
}
