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
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoadShapeTest {

    private static Map<BlockVector2, RoadShape.Column> byColumn(List<RoadShape.Column> columns) {
        return columns.stream().collect(Collectors.toMap(c -> BlockVector2.at(c.x(), c.z()), c -> c));
    }

    @Test
    void flatRoadHasTheRequestedWidth() {
        Map<BlockVector2, RoadShape.Column> road = byColumn(RoadShape.compute(
            List.of(BlockVector3.at(0, 64, 0), BlockVector3.at(30, 64, 0)), 5, true, null));
        for (int x = 3; x <= 27; x++) {
            for (int z = -2; z <= 2; z++) {
                assertTrue(road.containsKey(BlockVector2.at(x, z)), x + "," + z);
                assertEquals(64, road.get(BlockVector2.at(x, z)).y());
            }
            assertFalse(road.containsKey(BlockVector2.at(x, 3)));
            assertFalse(road.containsKey(BlockVector2.at(x, -3)));
        }
    }

    @Test
    void outerColumnsAreEdges() {
        Map<BlockVector2, RoadShape.Column> road = byColumn(RoadShape.compute(
            List.of(BlockVector3.at(0, 64, 0), BlockVector3.at(30, 64, 0)), 5, true, null));
        assertTrue(road.get(BlockVector2.at(15, 2)).edge());
        assertTrue(road.get(BlockVector2.at(15, -2)).edge());
        assertFalse(road.get(BlockVector2.at(15, 1)).edge());
        assertFalse(road.get(BlockVector2.at(15, 0)).edge());
    }

    @Test
    void oneWideRoadIsConnected() {
        Map<BlockVector2, RoadShape.Column> road = byColumn(RoadShape.compute(
            List.of(BlockVector3.at(0, 64, 0), BlockVector3.at(20, 64, 13)), 1, true, null));
        for (int x = 0; x <= 20; x++) {
            int column = x;
            assertTrue(road.keySet().stream().anyMatch(c -> c.x() == column), "x=" + x);
        }
        assertTrue(road.values().stream().noneMatch(RoadShape.Column::edge));
    }

    @Test
    void flatRoadRampsBetweenPointHeights() {
        Map<BlockVector2, RoadShape.Column> road = byColumn(RoadShape.compute(
            List.of(BlockVector3.at(0, 60, 0), BlockVector3.at(40, 70, 0)), 3, true, null));
        assertEquals(60, road.get(BlockVector2.at(0, 0)).y());
        assertEquals(65, road.get(BlockVector2.at(20, 0)).y());
        assertEquals(70, road.get(BlockVector2.at(40, 0)).y());
        // Every block across the road is at the same height.
        assertEquals(road.get(BlockVector2.at(20, 0)).y(), road.get(BlockVector2.at(20, 1)).y());
    }

    @Test
    void roadFollowsTheGroundButSmoothsBumps() {
        // Flat ground at 64 with a one-block-wide wall of height 74 across the path.
        RoadShape.Ground ground = (x, _, _) -> x == 30 ? 74 : 64;
        Map<BlockVector2, RoadShape.Column> road = byColumn(RoadShape.compute(
            List.of(BlockVector3.at(0, 80, 0), BlockVector3.at(60, 80, 0)), 5, true, ground));
        assertEquals(64, road.get(BlockVector2.at(5, 0)).y());
        assertEquals(64, road.get(BlockVector2.at(55, 0)).y());
        int atWall = road.get(BlockVector2.at(30, 0)).y();
        assertTrue(atWall >= 64 && atWall <= 66, "height at wall: " + atWall);
    }

    @Test
    void roadClimbsAHill() {
        RoadShape.Ground ground = (x, _, _) -> 64 + x / 2;
        Map<BlockVector2, RoadShape.Column> road = byColumn(RoadShape.compute(
            List.of(BlockVector3.at(0, 64, 0), BlockVector3.at(60, 64, 0)), 3, true, ground));
        assertEquals(79, road.get(BlockVector2.at(30, 0)).y(), 1);
        assertTrue(road.get(BlockVector2.at(50, 0)).y() > road.get(BlockVector2.at(10, 0)).y());
    }

    @Test
    void curvedRoadPassesThroughEveryPoint() {
        List<BlockVector3> points = List.of(
            BlockVector3.at(0, 64, 0), BlockVector3.at(20, 64, 15), BlockVector3.at(40, 64, 0));
        Map<BlockVector2, RoadShape.Column> road = byColumn(RoadShape.compute(points, 3, false, null));
        for (BlockVector3 point : points) {
            assertTrue(road.containsKey(BlockVector2.at(point.x(), point.z())));
        }
    }
}
