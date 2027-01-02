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

package com.sk89q.worldedit.command.tool.brush;

import com.sk89q.worldedit.BaseWorldEditTest;
import com.sk89q.worldedit.function.generator.landscape.TestTerrain;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.Direction;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PullBrushTest extends BaseWorldEditTest {

    @BeforeAll
    static void registerBlocks() throws ReflectiveOperationException {
        TestTerrain.registerBlocks();
    }

    @AfterAll
    static void clearBlocks() throws ReflectiveOperationException {
        TestTerrain.clearBlocks();
    }

    @Test
    void amountFadesToTheEdge() {
        assertEquals(6, PullBrush.amount(0, 8, 6));
        assertEquals(0, PullBrush.amount(8.5, 8, 6));
        for (int i = 1; i <= 8; i++) {
            assertTrue(PullBrush.amount(i, 8, 6) <= PullBrush.amount(i - 1, 8, 6));
        }
    }

    @Test
    void pullsTheGroundUpAndPushesItDown() throws Exception {
        for (int way : new int[] {1, -1}) {
            TestTerrain terrain = new TestTerrain();
            terrain.ground(-15, 15, -15, 15, 0);
            new PullBrush(5, way < 0).build(terrain.editSession(), BlockVector3.ZERO, Direction.UP, null, 8);
            assertEquals(5 * way, terrain.top(0, 0));
            for (int x = -15; x <= 15; x++) {
                assertEquals("grass_block", terrain.at(x, terrain.top(x, 0), 0), "grass stays on top");
                if (x > 0) {
                    assertTrue(terrain.top(x, 0) * way <= terrain.top(x - 1, 0) * way);
                    assertTrue(Math.abs(terrain.top(x, 0) - terrain.top(x - 1, 0)) <= 2);
                }
                assertEquals(terrain.top(x, 0), terrain.top(0, x));
            }
            assertEquals(0, terrain.top(9, 0));
        }
    }

    @Test
    void pullsOutOfAWall() throws Exception {
        TestTerrain terrain = new TestTerrain();
        for (int x = -10; x <= 0; x++) {
            for (int y = -12; y <= 12; y++) {
                for (int z = -12; z <= 12; z++) {
                    terrain.set(x, y, z, "stone");
                }
            }
        }
        new PullBrush(4, false).build(terrain.editSession(), BlockVector3.ZERO, Direction.EAST, null, 6);
        for (int x = 1; x <= 4; x++) {
            assertEquals("stone", terrain.at(x, 0, 0));
        }
        assertEquals("air", terrain.at(5, 0, 0));
        assertEquals("air", terrain.at(1, 7, 0));
        assertEquals("air", terrain.at(4, 3, 0), "the edge of the bump is flatter");
    }

    @Test
    void treesStayOnTheGround() throws Exception {
        TestTerrain terrain = new TestTerrain();
        terrain.ground(-10, 10, -10, 10, 0);
        for (int y = 1; y <= 6; y++) {
            terrain.set(2, y, 0, "oak_log");
        }
        terrain.set(2, 7, 0, "oak_leaves");
        new PullBrush(3, false).build(terrain.editSession(), BlockVector3.ZERO, Direction.UP, null, 6);
        assertEquals("grass_block", terrain.at(2, 2, 0));
        assertEquals("oak_log", terrain.at(2, 3, 0));
        assertEquals(7, terrain.top(2, 0), "the tree itself does not move");
    }
}
