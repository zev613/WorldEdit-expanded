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
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static com.google.common.base.Preconditions.checkArgument;

/**
 * Picks random positions out of a list, optionally keeping them apart.
 */
public final class SurfaceScatter {

    private SurfaceScatter() {
    }

    /**
     * Pick positions at random.
     *
     * @param candidates the positions to pick from
     * @param density the fraction of candidates to pick, from 0 to 1
     * @param spacing the least horizontal distance between two picked positions, or 0 for no limit
     * @param random the source of randomness
     * @return the picked positions
     */
    public static List<BlockVector3> pick(List<BlockVector3> candidates, double density, double spacing, Random random) {
        checkArgument(density >= 0 && density <= 1, "density must be between 0 and 1");
        checkArgument(spacing >= 0, "spacing must be >= 0");

        List<BlockVector3> shuffled = new ArrayList<>(candidates);
        Collections.shuffle(shuffled, random);

        // Picked positions bucketed into cells as wide as the spacing, so only neighbours are compared.
        double cellSize = Math.max(1, spacing);
        Map<Long, List<BlockVector3>> cells = new HashMap<>();
        List<BlockVector3> picked = new ArrayList<>();
        for (BlockVector3 candidate : shuffled) {
            if (random.nextDouble() >= density) {
                continue;
            }
            int cellX = (int) Math.floor(candidate.x() / cellSize);
            int cellZ = (int) Math.floor(candidate.z() / cellSize);
            if (spacing > 0 && isCrowded(cells, candidate, cellX, cellZ, spacing)) {
                continue;
            }
            cells.computeIfAbsent(key(cellX, cellZ), ignored -> new ArrayList<>()).add(candidate);
            picked.add(candidate);
        }
        return picked;
    }

    private static boolean isCrowded(Map<Long, List<BlockVector3>> cells, BlockVector3 candidate,
                                     int cellX, int cellZ, double spacing) {
        for (int x = cellX - 1; x <= cellX + 1; x++) {
            for (int z = cellZ - 1; z <= cellZ + 1; z++) {
                for (BlockVector3 other : cells.getOrDefault(key(x, z), List.of())) {
                    if (Math.hypot(other.x() - candidate.x(), other.z() - candidate.z()) < spacing) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }
}
