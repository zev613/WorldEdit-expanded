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

package com.sk89q.worldedit.function.generator.landscape;

import com.sk89q.worldedit.BaseWorldEditTest;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SurfaceEditingTest extends BaseWorldEditTest {

    @BeforeAll
    static void registerBlocks() throws ReflectiveOperationException {
        TestTerrain.registerBlocks();
    }

    @AfterAll
    static void clearBlocks() throws ReflectiveOperationException {
        TestTerrain.clearBlocks();
    }

    private static SurfaceMover mover(TestTerrain terrain) {
        return new SurfaceMover(terrain.editSession(), SurfaceMover::isMovableGround);
    }

    private static void assertColumn(TestTerrain terrain, int topY, String... names) {
        for (int i = 0; i < names.length; i++) {
            assertEquals(names[i], terrain.at(0, topY - i, 0), "y " + (topY - i));
        }
    }

    @Test
    void raisingKeepsTheLayersAndThePlants() throws Exception {
        TestTerrain terrain = new TestTerrain();
        terrain.ground(0, 0, 0, 0, 0);
        terrain.set(0, 1, 0, "short_grass");
        mover(terrain).move(BlockVector3.ZERO, BlockVector3.UNIT_Y, 5);
        assertColumn(terrain, 7, "air", "short_grass", "grass_block", "dirt", "dirt", "stone", "stone", "stone",
            "stone", "stone");
    }

    @Test
    void loweringKeepsTheLayersAndThePlants() throws Exception {
        TestTerrain terrain = new TestTerrain();
        terrain.ground(0, 0, 0, 0, 0);
        terrain.set(0, 1, 0, "short_grass");
        mover(terrain).move(BlockVector3.ZERO, BlockVector3.UNIT_Y, -4);
        assertColumn(terrain, 1, "air", "air", "air", "air", "short_grass", "grass_block", "dirt", "dirt", "stone");
    }

    @Test
    void waterFlowsInAndTrunksGrowDown() throws Exception {
        for (String above : new String[] {"water", "oak_log"}) {
            TestTerrain terrain = new TestTerrain();
            terrain.ground(0, 0, 0, 0, 0);
            terrain.set(0, 1, 0, above);
            mover(terrain).move(BlockVector3.ZERO, BlockVector3.UNIT_Y, -2);
            assertColumn(terrain, 1, above, above, above, "grass_block", "dirt");
        }
    }

    @Test
    void groundIsNotDugThroughAndBlocksInTheWayStopIt() throws Exception {
        TestTerrain terrain = new TestTerrain();
        terrain.set(0, 0, 0, "grass_block");
        terrain.set(0, -1, 0, "dirt");
        mover(terrain).move(BlockVector3.ZERO, BlockVector3.UNIT_Y, -10);
        assertColumn(terrain, 0, "air", "grass_block", "air");

        terrain = new TestTerrain();
        terrain.ground(0, 0, 0, 0, 0);
        terrain.set(0, 3, 0, "chest");
        mover(terrain).move(BlockVector3.ZERO, BlockVector3.UNIT_Y, 10);
        assertColumn(terrain, 4, "air", "chest", "grass_block", "dirt", "dirt", "stone");

        terrain = new TestTerrain();
        terrain.set(0, 0, 0, "bedrock");
        assertEquals(0, mover(terrain).move(BlockVector3.ZERO, BlockVector3.UNIT_Y, 3));
    }

    @Test
    void blendingMixesOnlyNearTheSeam() throws Exception {
        TestTerrain terrain = new TestTerrain();
        terrain.ground(-12, 12, -12, 12, 0);
        for (int x = 0; x <= 12; x++) {
            for (int z = -12; z <= 12; z++) {
                terrain.set(x, 0, z, "stone");
            }
        }
        terrain.set(-1, 1, 0, "chest");
        int changed = new SurfaceBlender(terrain.editSession(), new Random(5)).blend(BlockVector3.ZERO, 10, 3);
        assertTrue(changed > 15, "changed " + changed);
        int[] stoneByColumn = new int[25];
        for (int x = -12; x <= 12; x++) {
            for (int z = -12; z <= 12; z++) {
                String top = terrain.at(x, 0, z);
                assertTrue(top.equals("stone") || top.equals("grass_block"), top + " came up from below");
                assertEquals("dirt", terrain.at(x, -1, z), "the layer under the surface stays");
                stoneByColumn[x + 12] += top.equals("stone") ? 1 : 0;
            }
        }
        assertEquals(0, stoneByColumn[12 - 4], "nothing spreads further than the distance");
        assertEquals(25, stoneByColumn[12 + 3]);
        assertTrue(stoneByColumn[12 - 1] > stoneByColumn[12 - 3], "less stone further from the seam");
        assertEquals("chest", terrain.at(-1, 1, 0));
    }

    @Test
    void edgesSlopeIntoTheLandAround() throws Exception {
        for (int height : new int[] {9, -7}) {
            TestTerrain terrain = new TestTerrain();
            terrain.ground(-30, 30, -30, 30, 0);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) {
                    for (int y = -12; y <= 9; y++) {
                        terrain.set(x, y, z, y <= height ? "sand" : "air");
                    }
                }
            }
            CuboidRegion region = new CuboidRegion(BlockVector3.at(-5, -8, -5), BlockVector3.at(5, 9, 5));
            EdgeBlender.Result result =
                new EdgeBlender(terrain.editSession(), region, 14, new Random(2)).blend(true, true);
            assertEquals(40, result.edge());
            int sand = 0;
            for (int z = -5; z <= 5; z++) {
                int last = height;
                for (int x = 6; x <= 30; x++) {
                    int top = terrain.top(x, z);
                    assertTrue(Math.abs(top - last) <= 2, height + ": step from " + last + " to " + top + " at " + x);
                    assertTrue(Math.abs(top) <= Math.abs(last), height + ": goes back evenly at " + x);
                    sand += terrain.at(x, top, z).equals("sand") ? 1 : 0;
                    last = top;
                }
                assertEquals(0, last);
                assertEquals("grass_block", terrain.at(25, 0, z));
            }
            assertTrue(sand > 10, "some sand is scattered outside: " + sand);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) {
                    assertEquals(height, terrain.top(x, z), "the selection stays");
                    assertEquals("sand", terrain.at(x, height, z));
                }
            }
        }
    }

    @Test
    void edgeOptionsKeepShapeOrBlocks() throws Exception {
        for (boolean shape : new boolean[] {true, false}) {
            TestTerrain terrain = new TestTerrain();
            terrain.ground(-20, 20, -20, 20, 0);
            for (int y = 0; y <= 4; y++) {
                terrain.set(0, y, 0, "sand");
                terrain.set(1, y, 0, "sand");
            }
            CuboidRegion region = new CuboidRegion(BlockVector3.at(0, 0, 0), BlockVector3.at(1, 4, 0));
            new EdgeBlender(terrain.editSession(), region, 8, new Random(2)).blend(shape, !shape);
            boolean sand = false;
            for (int x = -12; x <= 12; x++) {
                for (int z = 1; z <= 12; z++) {
                    sand |= terrain.at(x, terrain.top(x, z), z).equals("sand");
                }
            }
            assertEquals(!shape, sand);
            if (shape) {
                assertNotEquals(0, terrain.top(0, 1));
            } else {
                assertEquals(0, terrain.top(0, 1));
            }
        }
    }
}
