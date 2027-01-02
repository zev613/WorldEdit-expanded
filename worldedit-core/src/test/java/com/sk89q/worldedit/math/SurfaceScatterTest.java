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

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SurfaceScatterTest {

    private static List<BlockVector3> grid(int size) {
        List<BlockVector3> positions = new ArrayList<>();
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                positions.add(BlockVector3.at(x - size / 2, 64, z - size / 2));
            }
        }
        return positions;
    }

    @Test
    void densityControlsHowManyArePicked() {
        List<BlockVector3> candidates = grid(100);
        List<BlockVector3> picked = SurfaceScatter.pick(candidates, 0.1, 0, new Random(1));
        assertEquals(1000, picked.size(), 150);
        assertTrue(candidates.containsAll(picked));
        assertEquals(picked.size(), new HashSet<>(picked).size());
    }

    @Test
    void fullDensityPicksEverything() {
        assertEquals(400, SurfaceScatter.pick(grid(20), 1, 0, new Random(1)).size());
    }

    @Test
    void zeroDensityPicksNothing() {
        assertTrue(SurfaceScatter.pick(grid(20), 0, 0, new Random(1)).isEmpty());
    }

    @Test
    void spacingKeepsPicksApart() {
        List<BlockVector3> picked = SurfaceScatter.pick(grid(100), 1, 6, new Random(1));
        assertTrue(picked.size() > 50, "only " + picked.size() + " picked");
        for (int i = 0; i < picked.size(); i++) {
            for (int j = i + 1; j < picked.size(); j++) {
                BlockVector3 a = picked.get(i);
                BlockVector3 b = picked.get(j);
                assertTrue(Math.hypot(a.x() - b.x(), a.z() - b.z()) >= 6, a + " and " + b);
            }
        }
    }
}
