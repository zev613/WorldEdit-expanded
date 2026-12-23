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

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RevolutionTest {

    @Test
    void singleBlockBecomesARing() {
        Map<BlockVector3, String> ring = Revolution.revolve(
            Map.of(BlockVector3.at(5, 10, 0), "stone"), 0, 0, 0, 360);
        assertEquals("stone", ring.get(BlockVector3.at(5, 10, 0)));
        assertEquals("stone", ring.get(BlockVector3.at(-5, 10, 0)));
        assertEquals("stone", ring.get(BlockVector3.at(0, 10, 5)));
        assertEquals("stone", ring.get(BlockVector3.at(0, 10, -5)));
        assertEquals("stone", ring.get(BlockVector3.at(3, 10, 4)));
        assertNull(ring.get(BlockVector3.at(0, 10, 0)));
        assertNull(ring.get(BlockVector3.at(2, 10, 2)));
        assertTrue(ring.keySet().stream().allMatch(v -> v.y() == 10));
        // Every block of the ring touches another one, so the ring has no gaps.
        for (BlockVector3 position : ring.keySet()) {
            assertTrue(ring.keySet().stream().anyMatch(other -> !other.equals(position)
                && Math.abs(other.x() - position.x()) <= 1 && Math.abs(other.z() - position.z()) <= 1));
        }
    }

    @Test
    void profileKeepsEachHeightAndBlock() {
        Map<BlockVector3, String> profile = new LinkedHashMap<>();
        profile.put(BlockVector3.at(13, 0, 20), "base");
        profile.put(BlockVector3.at(12, 1, 20), "wall");
        profile.put(BlockVector3.at(10, 2, 20), "cap");
        Map<BlockVector3, String> solid = Revolution.revolve(profile, 10, 20, 0, 360);
        assertEquals("base", solid.get(BlockVector3.at(7, 0, 20)));
        assertEquals("base", solid.get(BlockVector3.at(10, 0, 23)));
        assertEquals("wall", solid.get(BlockVector3.at(10, 1, 18)));
        assertNull(solid.get(BlockVector3.at(10, 1, 23)));
        // A block on the axis stays a single block.
        assertEquals(1, solid.values().stream().filter("cap"::equals).count());
        assertEquals("cap", solid.get(BlockVector3.at(10, 2, 20)));
    }

    @Test
    void partialSweepCoversOnlyItsAngles() {
        Map<BlockVector3, String> quarter = Revolution.revolve(
            Map.of(BlockVector3.at(6, 0, 0), "stone"), 0, 0, 0, 90);
        assertTrue(quarter.containsKey(BlockVector3.at(6, 0, 0)));
        assertTrue(quarter.containsKey(BlockVector3.at(0, 0, 6)));
        assertTrue(quarter.containsKey(BlockVector3.at(4, 0, 4)));
        assertFalse(quarter.containsKey(BlockVector3.at(-6, 0, 0)));
        assertFalse(quarter.containsKey(BlockVector3.at(0, 0, -6)));
        assertFalse(quarter.containsKey(BlockVector3.at(4, 0, -4)));
    }

    @Test
    void sweepCanCrossZeroDegrees() {
        Map<BlockVector3, String> arc = Revolution.revolve(
            Map.of(BlockVector3.at(6, 0, 0), "stone"), 0, 0, 270, 450);
        assertTrue(arc.containsKey(BlockVector3.at(0, 0, -6)));
        assertTrue(arc.containsKey(BlockVector3.at(6, 0, 0)));
        assertTrue(arc.containsKey(BlockVector3.at(0, 0, 6)));
        assertFalse(arc.containsKey(BlockVector3.at(-6, 0, 0)));
    }
}
