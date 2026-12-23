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

package com.sk89q.worldedit.math;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleFunction;

import static com.google.common.base.Preconditions.checkArgument;

/**
 * Computes the columns of a road that follows a path.
 */
public final class RoadShape {

    private static final int SAMPLES_PER_BLOCK = 6;

    private RoadShape() {
    }

    /**
     * One column of a road.
     *
     * @param x the X coordinate of the column
     * @param z the Z coordinate of the column
     * @param y the height of the road surface
     * @param edge true if the column is on the outer edge of the road
     */
    public record Column(int x, int z, int y, boolean edge) {
    }

    /**
     * Looks up the height of the ground under the road.
     */
    @FunctionalInterface
    public interface Ground {
        /**
         * Get the height of the top ground block in a column.
         *
         * @param x the X coordinate of the column
         * @param z the Z coordinate of the column
         * @param guideY the height of the road's path at this point, as a place to start looking
         * @return the height of the top ground block
         */
        int heightAt(int x, int z, int guideY);
    }

    /**
     * Compute a road.
     *
     * @param points the points the road passes through, at least two
     * @param width the width of the road in blocks
     * @param straight true to join the points with straight lines rather than a curve
     * @param ground the ground for the road to follow, or null to follow the heights of the points
     * @return the columns of the road
     */
    public static List<Column> compute(List<BlockVector3> points, int width, boolean straight, Ground ground) {
        checkArgument(points.size() >= 2, "At least two points are required");
        checkArgument(width >= 1, "width must be >= 1");

        DoubleFunction<Vector3> path = straight || points.size() == 2
            ? PathShapes.polyline(points) : PathShapes.spline(points);
        double length = 0;
        for (int i = 1; i < points.size(); i++) {
            length += points.get(i).toVector3().distance(points.get(i - 1).toVector3());
        }
        int steps = Math.max(1, (int) Math.ceil(length * SAMPLES_PER_BLOCK));

        Vector3[] samples = new Vector3[steps + 1];
        double[] heights = new double[steps + 1];
        Map<Long, Integer> groundCache = new LinkedHashMap<>();
        for (int i = 0; i <= steps; i++) {
            Vector3 sample = path.apply((double) i / steps);
            samples[i] = sample;
            if (ground == null) {
                heights[i] = sample.y() - 0.5;
            } else {
                int x = (int) Math.floor(sample.x());
                int z = (int) Math.floor(sample.z());
                int guideY = (int) Math.floor(sample.y());
                heights[i] = groundCache.computeIfAbsent(key(x, z), _ -> ground.heightAt(x, z, guideY));
            }
        }
        if (ground != null) {
            // Average the ground along the path so the road does not copy every bump.
            heights = smooth(heights, width * SAMPLES_PER_BLOCK);
        }

        double half = width / 2.0;
        Map<Long, double[]> best = new LinkedHashMap<>();
        for (int i = 0; i <= steps; i++) {
            double sx = samples[i].x();
            double sz = samples[i].z();
            int height = (int) Math.round(heights[i]);
            consider(best, (int) Math.floor(sx), (int) Math.floor(sz), 0, height);
            for (int x = (int) Math.floor(sx - half); x <= Math.floor(sx + half); x++) {
                for (int z = (int) Math.floor(sz - half); z <= Math.floor(sz + half); z++) {
                    double distance = Math.hypot(x + 0.5 - sx, z + 0.5 - sz);
                    if (distance <= half) {
                        consider(best, x, z, distance, height);
                    }
                }
            }
        }

        List<Column> columns = new ArrayList<>(best.size());
        for (double[] entry : best.values()) {
            boolean edge = width >= 3 && entry[2] > half - 1;
            columns.add(new Column((int) entry[0], (int) entry[1], (int) entry[3], edge));
        }
        return columns;
    }

    private static void consider(Map<Long, double[]> best, int x, int z, double distance, int height) {
        double[] current = best.get(key(x, z));
        if (current == null) {
            best.put(key(x, z), new double[] { x, z, distance, height });
        } else if (distance < current[2]) {
            current[2] = distance;
            current[3] = height;
        }
    }

    private static double[] smooth(double[] values, int radius) {
        double[] sums = new double[values.length + 1];
        for (int i = 0; i < values.length; i++) {
            sums[i + 1] = sums[i] + values[i];
        }
        double[] result = new double[values.length];
        for (int i = 0; i < values.length; i++) {
            int from = Math.max(0, i - radius);
            int to = Math.min(values.length - 1, i + radius);
            result[i] = (sums[to + 1] - sums[from]) / (to - from + 1);
        }
        return result;
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }
}
