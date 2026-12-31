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
import com.sk89q.worldedit.math.Vector3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Cave systems: winding tunnels that branch off each other, wider caverns, and stalactites and
 * stalagmites left standing. All tunnels are connected.
 */
public final class CaveGenerator {

    /**
     * The part number of the space to carve out.
     */
    public static final int SPACE = 1;

    /**
     * The settings, in the order plain numbers fill them.
     */
    public static final List<ShapeParameter> PARAMETERS = List.of(
        new ShapeParameter("radius", 3, 1, 16, "the usual tunnel radius in blocks"),
        new ShapeParameter("tunnels", 0, 0, 200, "the number of tunnels (0 = to suit the selection)").whole(),
        new ShapeParameter("caverns", 0.3, 0, 1, "how many tunnels end in a cavern, 0 none to 1 all"),
        new ShapeParameter("spikes", 0.1, 0, 1, "stalactites and stalagmites, 0 none to 1 crowded"),
        NatureMath.SEED
    );

    /**
     * Tells which positions hold rock that a stalactite or stalagmite can be attached to.
     */
    @FunctionalInterface
    public interface Rock {

        /**
         * Whether there is rock at a position.
         *
         * @param x x
         * @param y y
         * @param z z
         * @return true if there is
         */
        boolean isRock(int x, int y, int z);
    }

    private CaveGenerator() {
    }

    /**
     * Generate caves in a box from 0,0,0 to the size minus one.
     *
     * @param sizeX blocks along x
     * @param sizeY blocks along y
     * @param sizeZ blocks along z
     * @param parameters the settings
     * @param seed the seed
     * @param rock where rock is; stalactites and stalagmites only grow from it
     * @return a model with {@link #SPACE} where blocks should be removed
     */
    public static NatureModel generate(int sizeX, int sizeY, int sizeZ, ShapeParameters parameters, long seed,
                                       Rock rock) {
        int smallest = Math.min(sizeX, Math.min(sizeY, sizeZ));
        if (smallest < 3) {
            throw new IllegalArgumentException("Select an area at least 3 blocks wide, long and high for caves");
        }
        if ((long) sizeX * sizeY * sizeZ > NatureModel.MAX_VOLUME) {
            throw new IllegalArgumentException("That selection is too big for caves: at most "
                + NatureModel.MAX_VOLUME + " blocks (about 200x200x200)");
        }
        NatureModel model = new NatureModel(0, 0, 0, sizeX - 1, sizeY - 1, sizeZ - 1);
        Vector3 size = Vector3.at(sizeX - 1, sizeY - 1, sizeZ - 1);
        Random random = new Random(seed);
        // keep a block of rock between the caves and the sides of the selection
        double radius = Math.min(parameters.get("radius"), (smallest - 2) / 2.0);
        int tunnels = parameters.getInt("tunnels");
        if (tunnels == 0) {
            double volume = (double) sizeX * sizeY * sizeZ;
            tunnels = (int) Math.clamp(Math.round(volume / (2500 * radius * radius)), 2, 200);
        }

        List<Vector3> path = new ArrayList<>();
        path.add(randomPoint(random, size, radius));
        for (int i = 0; i < tunnels; i++) {
            Vector3 start = path.get(random.nextInt(path.size()));
            Vector3 target = randomPoint(random, size, radius);
            Vector3 end = tunnel(model, random, size, radius, start, target, path);
            if (random.nextDouble() < parameters.get("caverns")) {
                cavern(model, random, size, radius, end);
            }
        }
        spikes(model, random, parameters.get("spikes"), rock);
        return model;
    }

    private static Vector3 randomPoint(Random random, Vector3 size, double radius) {
        return clamp(Vector3.at(random.nextDouble() * size.x(), random.nextDouble() * size.y(),
            random.nextDouble() * size.z()), size, radius + 1);
    }

    private static Vector3 clamp(Vector3 point, Vector3 size, double margin) {
        return Vector3.at(clamp(point.x(), size.x(), margin), clamp(point.y(), size.y(), margin),
            clamp(point.z(), size.z(), margin));
    }

    private static double clamp(double value, double size, double margin) {
        return size <= 2 * margin ? size / 2 : Math.clamp(value, margin, size - margin);
    }

    /**
     * Wander from one point to another, carving on the way.
     */
    private static Vector3 tunnel(NatureModel model, Random random, Vector3 size, double radius, Vector3 start,
                                  Vector3 target, List<Vector3> path) {
        Vector3 position = start;
        double azimuth = random.nextDouble() * Math.PI * 2;
        Vector3 direction = NatureMath.direction(azimuth, NatureMath.between(random, -0.3, 0.3));
        double phase = random.nextDouble() * Math.PI * 2;
        double width = NatureMath.between(random, 0.7, 1.0);
        int steps = 20 + (int) (3 * start.distance(target));
        for (int i = 0; i < steps; i++) {
            double wide = radius * width * (0.85 + 0.15 * Math.sin(phase + i * 0.17));
            NatureMath.ball(model, position, Math.max(0.9, wide), SPACE);
            path.add(position);
            Vector3 way = target.subtract(position);
            double left = way.length();
            if (left < 1.5) {
                break;
            }
            Vector3 wobble = Vector3.at(random.nextGaussian(), random.nextGaussian() * 0.5, random.nextGaussian());
            // steer harder when close, so the tunnel arrives instead of circling
            direction = direction.multiply(left < 8 ? 0.4 : 1).add(way.multiply((left < 8 ? 0.5 : 0.12) / left))
                .add(wobble.multiply(0.16));
            direction = direction.lengthSq() < 1e-9 ? way.multiply(1 / left) : direction.normalize();
            position = clamp(position.add(direction), size, radius + 1);
        }
        return position;
    }

    private static void cavern(NatureModel model, Random random, Vector3 size, double radius, Vector3 center) {
        double rx = radius * NatureMath.between(random, 2, 3.5);
        double ry = radius * NatureMath.between(random, 1.3, 2);
        double rz = radius * NatureMath.between(random, 2, 3.5);
        SeededNoise noise = new SeededNoise(random.nextLong(), 21, 1.5, 3);
        for (int x = Math.max(1, (int) (center.x() - rx)); x <= Math.min(size.x() - 1, center.x() + rx); x++) {
            double ux = (x - center.x()) / rx;
            for (int y = Math.max(1, (int) (center.y() - ry)); y <= Math.min(size.y() - 1, center.y() + ry); y++) {
                double uy = (y - center.y()) / ry;
                for (int z = Math.max(1, (int) (center.z() - rz)); z <= Math.min(size.z() - 1, center.z() + rz); z++) {
                    double uz = (z - center.z()) / rz;
                    double r = Math.sqrt(ux * ux + uy * uy + uz * uz);
                    // scaling along each ray keeps the cavern in one piece
                    if (r < 1e-9 || r < 1 - 0.4 * noise.unit(ux / r, uy / r, uz / r)) {
                        model.set(x, y, z, SPACE);
                    }
                }
            }
        }
    }

    /**
     * Leave some rock hanging from ceilings and standing on floors, where there is room to walk past.
     */
    private static void spikes(NatureModel model, Random random, double amount, Rock rock) {
        if (amount <= 0) {
            return;
        }
        for (int x = model.getMinX(); x <= model.getMaxX(); x++) {
            for (int z = model.getMinZ(); z <= model.getMaxZ(); z++) {
                int floor = -1;
                for (int y = model.getMinY(); y <= model.getMaxY(); y++) {
                    if (model.get(x, y, z) == 0) {
                        continue;
                    }
                    if (model.get(x, y - 1, z) == 0) {
                        floor = y;
                    }
                    if (model.get(x, y + 1, z) != 0) {
                        continue;
                    }
                    int room = y - floor + 1;
                    int longest = room * 2 / 5;
                    if (longest < 1 || random.nextDouble() >= amount * 0.35) {
                        continue;
                    }
                    if (rock.isRock(x, y + 1, z)) {
                        int length = 1 + random.nextInt(longest);
                        for (int i = 0; i < length; i++) {
                            model.set(x, y - i, z, 0);
                        }
                    }
                    if (random.nextBoolean() && rock.isRock(x, floor - 1, z)) {
                        int length = 1 + random.nextInt(longest);
                        for (int i = 0; i < length; i++) {
                            model.set(x, floor + i, z, 0);
                        }
                    }
                }
            }
        }
    }
}
