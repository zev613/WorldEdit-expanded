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

package com.sk89q.worldedit.function.generator.mesh;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;

import java.util.BitSet;

/**
 * Turns the triangles of a {@link Mesh} into blocks.
 */
public final class MeshVoxelizer {

    /**
     * The largest size, in blocks along the longest side.
     */
    public static final int MAX_SIZE = 256;

    /**
     * Blocks between the points checked on each triangle. Below one block, so a closed model has no
     * gaps that its inside could leak out of.
     */
    private static final double SPACING = 0.5;

    private static final long MAX_SAMPLES = 400_000_000L;

    /**
     * Receives the blocks of a model.
     */
    @FunctionalInterface
    public interface Visitor {

        /**
         * Visit one block.
         *
         * @param x the x offset, centred on the placement position
         * @param y the y offset, 0 at the bottom
         * @param z the z offset, centred on the placement position
         * @param rgb the colour as {@code 0xRRGGBB}, or -1 if the model gives none
         */
        void visit(int x, int y, int z, int rgb);
    }

    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final BitSet filled;
    private final Int2ObjectOpenHashMap<int[]> colours = new Int2ObjectOpenHashMap<>();

    private MeshVoxelizer(int sizeX, int sizeY, int sizeZ) {
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.filled = new BitSet(sizeX * sizeY * sizeZ);
    }

    /**
     * Turn a model into blocks.
     *
     * @param mesh the model
     * @param size the number of blocks along its longest side
     * @param upIsZ whether z points up in the model, instead of y
     * @param degrees how far to turn it, clockwise seen from above; at 0 its front faces south
     * @param solid whether to fill the inside
     * @return the blocks
     */
    public static MeshVoxelizer voxelize(Mesh mesh, int size, boolean upIsZ, double degrees, boolean solid) {
        if (size < 1 || size > MAX_SIZE) {
            throw new IllegalArgumentException("The size must be between 1 and " + MAX_SIZE);
        }
        double angle = Math.toRadians(degrees);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double[] points = new double[mesh.size() * 9];
        double[] low = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
        double[] high = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (int triangle = 0; triangle < mesh.size(); triangle++) {
            for (int corner = 0; corner < 3; corner++) {
                double x = mesh.corner(triangle, corner, 0);
                double y = mesh.corner(triangle, corner, upIsZ ? 2 : 1);
                double z = upIsZ ? -mesh.corner(triangle, corner, 1) : mesh.corner(triangle, corner, 2);
                double[] turned = {x * cos - z * sin, y, x * sin + z * cos};
                for (int axis = 0; axis < 3; axis++) {
                    points[triangle * 9 + corner * 3 + axis] = turned[axis];
                    low[axis] = Math.min(low[axis], turned[axis]);
                    high[axis] = Math.max(high[axis], turned[axis]);
                }
            }
        }
        double longest = Math.max(high[0] - low[0], Math.max(high[1] - low[1], high[2] - low[2]));
        if (!(longest > 0) || !Double.isFinite(size / longest) || !Double.isFinite(longest)) {
            throw new IllegalArgumentException("That model has no size");
        }
        double scale = size / longest;
        int[] sizes = new int[3];
        for (int axis = 0; axis < 3; axis++) {
            sizes[axis] = Math.clamp((int) Math.ceil((high[axis] - low[axis]) * scale - 1e-6), 1, size);
        }
        for (int i = 0; i < points.length; i++) {
            points[i] = (points[i] - low[i % 3]) * scale;
        }
        MeshVoxelizer result = new MeshVoxelizer(sizes[0], sizes[1], sizes[2]);
        long samples = 0;
        for (int triangle = 0; triangle < mesh.size(); triangle++) {
            samples += result.draw(mesh, points, triangle);
            if (samples > MAX_SAMPLES) {
                throw new IllegalArgumentException("That model is too detailed for this size; try a smaller size");
            }
        }
        if (solid) {
            result.fillInside();
        }
        return result;
    }

    private int index(int x, int y, int z) {
        return (y * sizeZ + z) * sizeX + x;
    }

    private static double distance(double[] points, int a, int b) {
        double dx = points[a] - points[b];
        double dy = points[a + 1] - points[b + 1];
        double dz = points[a + 2] - points[b + 2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * Mark the blocks a triangle passes through, by checking points on lines parallel to its longest side.
     *
     * @return the number of points checked
     */
    private long draw(Mesh mesh, double[] points, int triangle) {
        int base = triangle * 9;
        double ab = distance(points, base, base + 3);
        double bc = distance(points, base + 3, base + 6);
        double ca = distance(points, base + 6, base);
        // a and b are the ends of the longest side
        int a = ab >= bc && ab >= ca ? 0 : bc >= ca ? 1 : 2;
        int b = (a + 1) % 3;
        int c = (a + 2) % 3;
        double side = Math.max(ab, Math.max(bc, ca));
        double half = (ab + bc + ca) / 2;
        double area = Math.sqrt(Math.max(0, half * (half - ab) * (half - bc) * (half - ca)));
        int rows = side == 0 ? 0 : (int) Math.ceil(2 * area / side / SPACING);
        Mesh.Material material = mesh.material(triangle);
        long samples = 0;
        for (int row = 0; row <= rows; row++) {
            double wc = rows == 0 ? 0 : (double) row / rows;
            int steps = (int) Math.ceil(side * (1 - wc) / SPACING);
            for (int step = 0; step <= steps; step++) {
                double wb = steps == 0 ? 0 : (1 - wc) * step / steps;
                double wa = 1 - wc - wb;
                int[] cell = new int[3];
                for (int axis = 0; axis < 3; axis++) {
                    cell[axis] = (int) Math.floor(wa * points[base + a * 3 + axis] + wb * points[base + b * 3 + axis]
                        + wc * points[base + c * 3 + axis]);
                }
                int index = index(Math.clamp(cell[0], 0, sizeX - 1), Math.clamp(cell[1], 0, sizeY - 1),
                    Math.clamp(cell[2], 0, sizeZ - 1));
                filled.set(index);
                samples++;
                if (material == null) {
                    continue;
                }
                int rgb = material.colour(
                    wa * mesh.texture(triangle, a, 0) + wb * mesh.texture(triangle, b, 0) + wc * mesh.texture(triangle, c, 0),
                    wa * mesh.texture(triangle, a, 1) + wb * mesh.texture(triangle, b, 1) + wc * mesh.texture(triangle, c, 1));
                if (rgb >= 0) {
                    addColour(index, rgb);
                }
            }
        }
        return samples;
    }

    private void addColour(int index, int rgb) {
        int[] sum = colours.computeIfAbsent(index, ignored -> new int[4]);
        // plenty for a good average, and the sums can't overflow
        if (sum[3] < 4096) {
            sum[0] += rgb >> 16 & 0xFF;
            sum[1] += rgb >> 8 & 0xFF;
            sum[2] += rgb & 0xFF;
            sum[3]++;
        }
    }

    /**
     * Fill everything that can't be reached from outside.
     */
    private void fillInside() {
        BitSet outside = new BitSet(sizeX * sizeY * sizeZ);
        IntArrayList queue = new IntArrayList();
        for (int y = 0; y < sizeY; y++) {
            for (int z = 0; z < sizeZ; z++) {
                boolean side = y == 0 || y == sizeY - 1 || z == 0 || z == sizeZ - 1;
                for (int x = 0; x < sizeX; x += side || sizeX == 1 ? 1 : sizeX - 1) {
                    reach(outside, queue, x, y, z);
                }
            }
        }
        while (!queue.isEmpty()) {
            int index = queue.popInt();
            int x = index % sizeX;
            int z = index / sizeX % sizeZ;
            int y = index / (sizeX * sizeZ);
            reach(outside, queue, x - 1, y, z);
            reach(outside, queue, x + 1, y, z);
            reach(outside, queue, x, y - 1, z);
            reach(outside, queue, x, y + 1, z);
            reach(outside, queue, x, y, z - 1);
            reach(outside, queue, x, y, z + 1);
        }
        outside.flip(0, sizeX * sizeY * sizeZ);
        filled.or(outside);
    }

    private void reach(BitSet outside, IntArrayList queue, int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= sizeX || y >= sizeY || z >= sizeZ) {
            return;
        }
        int index = index(x, y, z);
        if (!filled.get(index) && !outside.get(index)) {
            outside.set(index);
            queue.add(index);
        }
    }

    public int getSizeX() {
        return sizeX;
    }

    public int getSizeY() {
        return sizeY;
    }

    public int getSizeZ() {
        return sizeZ;
    }

    /**
     * The number of blocks.
     *
     * @return the count
     */
    public int count() {
        return filled.cardinality();
    }

    /**
     * Visit every block, bottom layer first.
     *
     * @param visitor the visitor
     */
    public void forEach(Visitor visitor) {
        for (int index = filled.nextSetBit(0); index >= 0; index = filled.nextSetBit(index + 1)) {
            int[] sum = colours.get(index);
            int rgb = sum == null ? -1 : ((sum[0] / sum[3]) << 16) | ((sum[1] / sum[3]) << 8) | (sum[2] / sum[3]);
            visitor.visit(index % sizeX - sizeX / 2, index / (sizeX * sizeZ), index / sizeX % sizeZ - sizeZ / 2, rgb);
        }
    }
}
