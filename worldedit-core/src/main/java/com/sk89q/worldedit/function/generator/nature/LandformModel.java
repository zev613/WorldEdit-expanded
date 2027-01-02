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

import java.util.Arrays;

import static com.google.common.base.Preconditions.checkArgument;

/**
 * A piece of land made of columns, each filled from a lowest to a highest block. This takes far less
 * memory than a box of voxels, so landforms can be hundreds of blocks wide.
 *
 * <p>Positions are offsets from the placement position.</p>
 */
public final class LandformModel {

    /**
     * Receives the blocks of a landform.
     */
    @FunctionalInterface
    public interface Visitor {

        /**
         * Visit one block.
         *
         * @param x the x offset
         * @param y the y offset
         * @param z the z offset
         * @param surface whether it is the top block of its column
         */
        void visit(int x, int y, int z, boolean surface);
    }

    private static final int EMPTY = Integer.MIN_VALUE;

    private final int min;
    private final int size;
    private final boolean standing;
    private final int[] bottoms;
    private final int[] tops;

    /**
     * Create an empty square landform centred on the placement position.
     *
     * @param width the number of blocks across
     * @param standing whether it stands on the ground, so that a hollow one needs no floor
     */
    LandformModel(int width, boolean standing) {
        checkArgument(width > 0, "width must be positive");
        this.min = -(width / 2);
        this.size = width;
        this.standing = standing;
        this.bottoms = new int[width * width];
        this.tops = new int[width * width];
        Arrays.fill(tops, EMPTY);
    }

    private int index(int x, int z) {
        int dx = x - min;
        int dz = z - min;
        return dx < 0 || dz < 0 || dx >= size || dz >= size ? -1 : dz * size + dx;
    }

    void setColumn(int x, int z, int bottom, int top) {
        int index = index(x, z);
        if (index >= 0 && top >= bottom) {
            bottoms[index] = bottom;
            tops[index] = top;
        }
    }

    /**
     * The lowest x and z offset.
     *
     * @return the offset
     */
    public int getMin() {
        return min;
    }

    /**
     * The highest x and z offset.
     *
     * @return the offset
     */
    public int getMax() {
        return min + size - 1;
    }

    /**
     * Whether a column has any blocks.
     *
     * @param x x
     * @param z z
     * @return true if it has
     */
    public boolean hasColumn(int x, int z) {
        int index = index(x, z);
        return index >= 0 && tops[index] != EMPTY;
    }

    /**
     * Whether a block is part of the (solid) landform.
     *
     * @param x x
     * @param y y
     * @param z z
     * @return true if it is
     */
    public boolean contains(int x, int y, int z) {
        int index = index(x, z);
        return index >= 0 && tops[index] != EMPTY && y <= tops[index] && y >= bottoms[index];
    }

    private boolean isShell(int x, int y, int z) {
        return !contains(x, y + 1, z)
            || !contains(x + 1, y, z) || !contains(x - 1, y, z)
            || !contains(x, y, z + 1) || !contains(x, y, z - 1)
            || (!standing && !contains(x, y - 1, z));
    }

    /**
     * Visit every block.
     *
     * @param hollow whether to visit only the outer layer
     * @param visitor the visitor
     */
    public void forEach(boolean hollow, Visitor visitor) {
        for (int i = 0; i < tops.length; i++) {
            if (tops[i] == EMPTY) {
                continue;
            }
            int x = i % size + min;
            int z = i / size + min;
            for (int y = bottoms[i]; y <= tops[i]; y++) {
                if (!hollow || isShell(x, y, z)) {
                    visitor.visit(x, y, z, y == tops[i]);
                }
            }
        }
    }

    /**
     * The number of blocks.
     *
     * @param hollow whether to count only the outer layer
     * @return the count
     */
    public long count(boolean hollow) {
        long[] count = new long[1];
        if (hollow) {
            forEach(true, (ignored, ignored2, ignored3, ignored4) -> count[0]++);
        } else {
            for (int i = 0; i < tops.length; i++) {
                if (tops[i] != EMPTY) {
                    count[0] += tops[i] - bottoms[i] + 1;
                }
            }
        }
        return count[0];
    }

    /**
     * The lowest block.
     *
     * @return its y offset
     */
    public int lowestY() {
        int lowest = Integer.MAX_VALUE;
        for (int i = 0; i < tops.length; i++) {
            if (tops[i] != EMPTY) {
                lowest = Math.min(lowest, bottoms[i]);
            }
        }
        return lowest;
    }

    /**
     * The highest block.
     *
     * @return its y offset
     */
    public int highestY() {
        return Arrays.stream(tops).max().orElse(EMPTY);
    }

    /**
     * The number of separate pieces, joined face to face.
     *
     * @return the number of pieces
     */
    public int pieces() {
        return label(new int[tops.length]).length - 1;
    }

    /**
     * Remove every piece except the biggest, so no crumbs are left around the edge.
     */
    void keepLargestPiece() {
        int[] labels = new int[tops.length];
        int[] sizes = label(labels);
        int best = 0;
        for (int group = 1; group < sizes.length; group++) {
            if (best == 0 || sizes[group] > sizes[best]) {
                best = group;
            }
        }
        for (int i = 0; i < tops.length; i++) {
            if (labels[i] != best) {
                tops[i] = EMPTY;
            }
        }
    }

    /**
     * Number the pieces from 1 and return how many columns each has, by number.
     */
    private int[] label(int[] labels) {
        int[] queue = new int[tops.length];
        int[] sizes = new int[16];
        int groups = 0;
        for (int start = 0; start < tops.length; start++) {
            if (tops[start] == EMPTY || labels[start] != 0) {
                continue;
            }
            groups++;
            if (groups >= sizes.length) {
                sizes = Arrays.copyOf(sizes, sizes.length * 2);
            }
            int head = 0;
            int tail = 0;
            queue[tail++] = start;
            labels[start] = groups;
            while (head < tail) {
                int current = queue[head++];
                int x = current % size;
                int z = current / size;
                int[] neighbours = {x > 0 ? current - 1 : -1, x < size - 1 ? current + 1 : -1,
                    z > 0 ? current - size : -1, z < size - 1 ? current + size : -1};
                for (int next : neighbours) {
                    if (next >= 0 && tops[next] != EMPTY && labels[next] == 0
                        && bottoms[next] <= tops[current] && bottoms[current] <= tops[next]) {
                        labels[next] = groups;
                        queue[tail++] = next;
                    }
                }
            }
            sizes[groups] = tail;
        }
        return Arrays.copyOf(sizes, groups + 1);
    }
}
