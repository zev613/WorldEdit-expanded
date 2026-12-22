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

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PathShapesTest {

    @Test
    void tautRopeIsAStraightLine() {
        Set<BlockVector3> rope = PathShapes.rope(BlockVector3.at(0, 10, 0), BlockVector3.at(20, 10, 0), 0, 1);
        assertEquals(21, rope.size());
        assertTrue(rope.stream().allMatch(v -> v.y() == 10 && v.z() == 0));
    }

    @Test
    void slackRopeSagsInTheMiddle() {
        Set<BlockVector3> rope = PathShapes.rope(BlockVector3.at(0, 10, 0), BlockVector3.at(20, 10, 0), 0.1, 1);
        assertTrue(rope.contains(BlockVector3.at(0, 10, 0)));
        assertTrue(rope.contains(BlockVector3.at(20, 10, 0)));
        int lowest = rope.stream().mapToInt(BlockVector3::y).min().orElseThrow();
        // sag = 20 * sqrt(3 * 0.1 / 8) = 3.87 blocks
        assertEquals(6, lowest);
        assertTrue(rope.contains(BlockVector3.at(10, lowest, 0)));
        assertTrue(rope.stream().allMatch(v -> v.y() <= 10 && v.z() == 0));
    }

    @Test
    void wideRopeIsABridge() {
        Set<BlockVector3> rope = PathShapes.rope(BlockVector3.at(0, 10, 0), BlockVector3.at(20, 10, 0), 0, 3);
        assertEquals(21 * 3, rope.size());
        assertTrue(rope.contains(BlockVector3.at(5, 10, -1)));
        assertTrue(rope.contains(BlockVector3.at(5, 10, 1)));
    }

    @Test
    void spikeTapersFromWideToNarrow() {
        Set<BlockVector3> spike = PathShapes.spike(
            List.of(BlockVector3.at(0, 0, 0), BlockVector3.at(0, 30, 0)), new double[] { 5, 0 }, false);
        assertTrue(spike.contains(BlockVector3.at(4, 0, 0)));
        assertFalse(spike.contains(BlockVector3.at(4, 20, 0)));
        assertTrue(spike.contains(BlockVector3.at(0, 30, 0)));
        assertFalse(spike.contains(BlockVector3.at(1, 30, 0)));
    }

    @Test
    void spikeWithThreeRadiiBulgesInTheMiddle() {
        Set<BlockVector3> spike = PathShapes.spike(
            List.of(BlockVector3.at(0, 0, 0), BlockVector3.at(0, 30, 0)), new double[] { 0, 5, 0 }, true);
        assertTrue(spike.contains(BlockVector3.at(4, 15, 0)));
        assertFalse(spike.contains(BlockVector3.at(4, 28, 0)));
    }

    @Test
    void curvedSpikePassesThroughEveryPoint() {
        List<BlockVector3> points = List.of(
            BlockVector3.at(0, 0, 0), BlockVector3.at(10, 8, 0), BlockVector3.at(20, 0, 5));
        Set<BlockVector3> spike = PathShapes.spike(points, new double[] { 2, 2 }, false);
        assertTrue(spike.containsAll(points));
    }

    @Test
    void dashesAlternateWithGaps() {
        Set<BlockVector3> dashes = PathShapes.dashes(
            List.of(BlockVector3.at(0, 0, 0), BlockVector3.at(11, 0, 0)), 3, 2, false);
        for (int x = 0; x <= 11; x++) {
            assertEquals(x % 5 < 3, dashes.contains(BlockVector3.at(x, 0, 0)), "x=" + x);
        }
        assertEquals(8, dashes.size());
    }

    @Test
    void dashesCanHaveDotsInTheGaps() {
        Set<BlockVector3> dashes = PathShapes.dashes(
            List.of(BlockVector3.at(0, 0, 0), BlockVector3.at(0, 0, 9)), 2, 3, true);
        assertTrue(dashes.contains(BlockVector3.at(0, 0, 3)));
        assertFalse(dashes.contains(BlockVector3.at(0, 0, 2)));
        assertFalse(dashes.contains(BlockVector3.at(0, 0, 4)));
    }

    @Test
    void dashPatternContinuesAroundCorners() {
        Set<BlockVector3> dashes = PathShapes.dashes(
            List.of(BlockVector3.at(0, 0, 0), BlockVector3.at(4, 0, 0), BlockVector3.at(4, 0, 4)), 3, 2, false);
        // Blocks along the path: x=0..4, then z=1..4. Pattern: on on on off off, repeated.
        assertTrue(dashes.contains(BlockVector3.at(2, 0, 0)));
        assertFalse(dashes.contains(BlockVector3.at(4, 0, 0)));
        assertTrue(dashes.contains(BlockVector3.at(4, 0, 1)));
        assertTrue(dashes.contains(BlockVector3.at(4, 0, 3)));
        assertFalse(dashes.contains(BlockVector3.at(4, 0, 4)));
    }
}
