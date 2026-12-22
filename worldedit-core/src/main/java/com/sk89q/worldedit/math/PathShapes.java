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

import com.sk89q.worldedit.math.interpolation.Interpolation;
import com.sk89q.worldedit.math.interpolation.KochanekBartelsInterpolation;
import com.sk89q.worldedit.math.interpolation.Node;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleFunction;

import static com.google.common.base.Preconditions.checkArgument;

/**
 * Computes the block positions of shapes that follow a path between points.
 */
public final class PathShapes {

    private static final double SAMPLES_PER_BLOCK = 4;

    private PathShapes() {
    }

    /**
     * Compute a rope that hangs between two points.
     *
     * @param pos1 the first end of the rope
     * @param pos2 the second end of the rope
     * @param extraLength how much longer than the straight distance the rope is, as a fraction (0.1 = 10%)
     * @param width the horizontal width of the rope in blocks; more than 1 makes a hanging bridge
     * @return the positions of the rope
     */
    public static Set<BlockVector3> rope(BlockVector3 pos1, BlockVector3 pos2, double extraLength, int width) {
        checkArgument(extraLength >= 0, "extraLength must be >= 0");
        checkArgument(width >= 1, "width must be >= 1");

        Vector3 start = center(pos1);
        Vector3 end = center(pos2);
        Vector3 span = end.subtract(start);
        double chord = span.length();
        // A shallow parabola of span L and sag s has length of about L * (1 + 8/3 * (s/L)^2).
        double sag = chord * Math.sqrt(3 * extraLength / 8);

        Vector3 side = Vector3.at(-span.z(), 0, span.x());
        boolean hasSide = side.lengthSq() > 1e-9 && width > 1;
        if (hasSide) {
            side = side.normalize();
        }

        Set<BlockVector3> result = new LinkedHashSet<>();
        int steps = Math.max(1, (int) Math.ceil((chord + 2 * sag) * SAMPLES_PER_BLOCK));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            Vector3 point = start.add(span.multiply(t)).subtract(0, sag * 4 * t * (1 - t), 0);
            if (!hasSide) {
                result.add(point.toBlockPoint());
                continue;
            }
            double half = (width - 1) / 2.0;
            for (double offset = -half; offset <= half + 1e-9; offset += 0.5) {
                result.add(point.add(side.multiply(offset)).toBlockPoint());
            }
        }
        return result;
    }

    /**
     * Compute a spike: a round tube along a path whose radius changes along its length.
     *
     * @param points the points the spike passes through, at least two
     * @param radii the radius at the start and end, or at the start, middle and end
     * @param straight true to join the points with straight lines rather than a curve
     * @return the positions of the spike
     */
    public static Set<BlockVector3> spike(List<BlockVector3> points, double[] radii, boolean straight) {
        checkArgument(points.size() >= 2, "At least two points are required");
        checkArgument(radii.length == 2 || radii.length == 3, "Two or three radii are required");

        DoubleFunction<Vector3> path = straight || points.size() == 2 ? polyline(points) : spline(points);
        double length = 0;
        for (int i = 1; i < points.size(); i++) {
            length += points.get(i).toVector3().distance(points.get(i - 1).toVector3());
        }

        // Measure the sampled path so the radius changes evenly along it.
        int steps = Math.max(1, (int) Math.ceil(length * SAMPLES_PER_BLOCK));
        Vector3[] samples = new Vector3[steps + 1];
        double[] travelled = new double[steps + 1];
        for (int i = 0; i <= steps; i++) {
            samples[i] = path.apply((double) i / steps);
            travelled[i] = i == 0 ? 0 : travelled[i - 1] + samples[i].distance(samples[i - 1]);
        }
        double total = travelled[steps];

        Set<BlockVector3> result = new LinkedHashSet<>();
        for (int i = 0; i <= steps; i++) {
            double fraction = total == 0 ? 0 : travelled[i] / total;
            addBall(result, samples[i], radiusAt(radii, fraction));
        }
        return result;
    }

    /**
     * Compute a dashed line through a list of points.
     *
     * @param points the points the line passes through, at least two
     * @param dashLength the length of each dash in blocks
     * @param gapLength the length of the gap between dashes in blocks
     * @param dots true to put a single block in the middle of each gap
     * @return the positions of the dashes
     */
    public static Set<BlockVector3> dashes(List<BlockVector3> points, int dashLength, int gapLength, boolean dots) {
        checkArgument(points.size() >= 2, "At least two points are required");
        checkArgument(dashLength >= 1, "dashLength must be >= 1");
        checkArgument(gapLength >= 1, "gapLength must be >= 1");

        int period = dashLength + gapLength;
        Set<BlockVector3> result = new LinkedHashSet<>();
        int counter = 0;
        for (int i = 1; i < points.size(); i++) {
            Vector3 start = center(points.get(i - 1));
            Vector3 span = center(points.get(i)).subtract(start);
            // Step so that the line advances one block along its longest axis each time.
            int steps = (int) Math.round(Math.max(Math.abs(span.x()), Math.max(Math.abs(span.y()), Math.abs(span.z()))));
            // The last block of a segment is the first block of the next one.
            int last = i == points.size() - 1 ? steps : steps - 1;
            for (int k = 0; k <= last; k++, counter++) {
                int phase = counter % period;
                boolean dot = dots && gapLength >= 3 && phase == dashLength + gapLength / 2;
                if (phase < dashLength || dot) {
                    double t = steps == 0 ? 0 : (double) k / steps;
                    result.add(start.add(span.multiply(t)).toBlockPoint());
                }
            }
        }
        return result;
    }

    private static double radiusAt(double[] radii, double fraction) {
        if (radii.length == 2) {
            return radii[0] + (radii[1] - radii[0]) * fraction;
        }
        if (fraction < 0.5) {
            return radii[0] + (radii[1] - radii[0]) * fraction * 2;
        }
        return radii[1] + (radii[2] - radii[1]) * (fraction * 2 - 1);
    }

    private static void addBall(Set<BlockVector3> result, Vector3 centre, double radius) {
        if (radius < 0.5) {
            result.add(centre.toBlockPoint());
            return;
        }
        double radiusSq = radius * radius;
        int minX = (int) Math.floor(centre.x() - radius);
        int minY = (int) Math.floor(centre.y() - radius);
        int minZ = (int) Math.floor(centre.z() - radius);
        int maxX = (int) Math.floor(centre.x() + radius);
        int maxY = (int) Math.floor(centre.y() + radius);
        int maxZ = (int) Math.floor(centre.z() + radius);
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (centre.distanceSq(Vector3.at(x + 0.5, y + 0.5, z + 0.5)) <= radiusSq) {
                        result.add(BlockVector3.at(x, y, z));
                    }
                }
            }
        }
    }

    private static DoubleFunction<Vector3> polyline(List<BlockVector3> points) {
        double[] travelled = new double[points.size()];
        for (int i = 1; i < points.size(); i++) {
            travelled[i] = travelled[i - 1] + points.get(i).toVector3().distance(points.get(i - 1).toVector3());
        }
        double total = travelled[points.size() - 1];
        return t -> {
            double target = t * total;
            int segment = 1;
            while (segment < points.size() - 1 && travelled[segment] < target) {
                segment++;
            }
            double segmentLength = travelled[segment] - travelled[segment - 1];
            double local = segmentLength == 0 ? 0 : (target - travelled[segment - 1]) / segmentLength;
            Vector3 from = center(points.get(segment - 1));
            return from.add(center(points.get(segment)).subtract(from).multiply(local));
        };
    }

    private static DoubleFunction<Vector3> spline(List<BlockVector3> points) {
        List<Node> nodes = new ArrayList<>(points.size());
        for (BlockVector3 point : points) {
            nodes.add(new Node(center(point)));
        }
        Interpolation interpolation = new KochanekBartelsInterpolation();
        interpolation.setNodes(nodes);
        return interpolation::getPosition;
    }

    private static Vector3 center(BlockVector3 position) {
        return position.toVector3().add(0.5, 0.5, 0.5);
    }
}
