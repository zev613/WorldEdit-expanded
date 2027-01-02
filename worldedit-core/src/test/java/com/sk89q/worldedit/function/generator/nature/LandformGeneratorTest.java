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
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LandformGeneratorTest {

    private static final int[] WIDTHS = {5, 12, 40, 101};

    private interface Generator {
        LandformModel generate(int width, ShapeParameters parameters, long seed);
    }

    private record Kind(String name, List<ShapeParameter> parameters, Generator generator) {
        LandformModel make(int width, long seed, String... settings) {
            return generator.generate(width, ShapeParameters.parse(parameters, List.of(settings)), seed);
        }
    }

    private static final Kind MOUNTAIN = new Kind("mountain", LandformGenerator.MOUNTAIN, LandformGenerator::mountain);
    private static final Kind MESA = new Kind("mesa", LandformGenerator.MESA, LandformGenerator::mesa);
    private static final Kind ISLAND = new Kind("island", LandformGenerator.ISLAND, LandformGenerator::island);
    private static final Kind DUNES = new Kind("dunes", LandformGenerator.DUNES, LandformGenerator::dunes);
    private static final List<Kind> KINDS = List.of(MOUNTAIN, MESA, ISLAND, DUNES);

    private static List<String> blocks(LandformModel model) {
        List<String> list = new ArrayList<>();
        model.forEach(false, (x, y, z, ignored) -> list.add(x + "," + y + "," + z));
        return list;
    }

    private static int height(LandformModel model) {
        return model.highestY() - model.lowestY() + 1;
    }

    @Test
    void landformsAreInOnePieceAndFitTheirWidth() {
        for (Kind kind : KINDS) {
            for (int width : WIDTHS) {
                for (long seed = 1; seed <= 5; seed++) {
                    LandformModel model = kind.make(width, seed);
                    String what = kind.name() + " " + width + " seed " + seed;
                    assertTrue(model.count(false) > 0, what + " is empty");
                    assertEquals(1, model.pieces(), what);
                    assertEquals(width, model.getMax() - model.getMin() + 1, what);
                }
            }
        }
    }

    @Test
    void anExplicitHeightIsReachedExactly() {
        for (Kind kind : KINDS) {
            for (long seed = 1; seed <= 5; seed++) {
                assertEquals(30, height(kind.make(80, seed, "30")), kind.name() + " seed " + seed);
                assertEquals(9, height(kind.make(80, seed, "height=9")), kind.name() + " seed " + seed);
            }
        }
    }

    @Test
    void withoutAHeightItFollowsTheWidth() {
        assertEquals(30, height(MOUNTAIN.make(60, 1)));
        assertEquals(20, height(MESA.make(60, 1)));
        assertEquals(30, height(ISLAND.make(60, 1)));
        assertEquals(10, height(DUNES.make(160, 1)));
    }

    @Test
    void mountainsAreFullNotSpiky() {
        for (long seed = 1; seed <= 10; seed++) {
            LandformModel mountain = MOUNTAIN.make(80, seed);
            // a perfect cone would be 26% of its box
            double share = mountain.count(false) / (80.0 * 80 * 40);
            assertTrue(share > 0.12, "seed " + seed + ": " + share);
            double smooth = MOUNTAIN.make(80, seed, "roughness=0").count(false) / (80.0 * 80 * 40);
            assertTrue(smooth > 0.24 && smooth < 0.32, "seed " + seed + ": " + smooth);
        }
    }

    @Test
    void mountainsStandOnThePositionAndIslandsHangBelowIt() {
        assertEquals(0, MOUNTAIN.make(40, 3).lowestY());
        assertEquals(0, MESA.make(40, 3).lowestY());
        assertEquals(0, DUNES.make(40, 3).lowestY());
        LandformModel island = ISLAND.make(40, 3, "20", "hills=0");
        assertEquals(-1, island.highestY());
        assertEquals(-20, island.lowestY());
    }

    @Test
    void sameSeedSameLandform() {
        for (Kind kind : KINDS) {
            assertEquals(blocks(kind.make(30, 7)), blocks(kind.make(30, 7)), kind.name());
            assertNotEquals(blocks(kind.make(30, 7)), blocks(kind.make(30, 8)), kind.name());
        }
    }

    @Test
    void hollowKeepsTheOutsideWithoutHoles() {
        for (Kind kind : List.of(MOUNTAIN, MESA, ISLAND)) {
            LandformModel model = kind.make(60, 2);
            List<String> shell = new ArrayList<>();
            model.forEach(true, (x, y, z, ignored) -> shell.add(x + "," + y + "," + z));
            assertEquals(shell.size(), model.count(true));
            assertTrue(shell.size() < model.count(false) / 2, kind.name());
            // every block that touches the air outside is there
            Set<String> kept = new HashSet<>(shell);
            model.forEach(false, (x, y, z, ignored) -> {
                if (!model.contains(x + 1, y, z) || !model.contains(x, y + 1, z) || !model.contains(x, y, z - 1)) {
                    assertTrue(kept.contains(x + "," + y + "," + z), kind.name());
                }
            });
        }
        // it stands on the ground, so it has no floor
        assertFalse(MOUNTAIN.make(60, 2).contains(0, -1, 0));
        boolean[] floor = new boolean[1];
        MOUNTAIN.make(60, 2).forEach(true, (x, y, z, ignored) -> floor[0] |= x == 0 && y == 0 && z == 0);
        assertFalse(floor[0]);
    }

    @Test
    void mesasHaveFlatTops() {
        LandformModel mesa = MESA.make(80, 4, "24");
        int[] counts = new int[2];
        mesa.forEach(false, (ignored, y, ignored2, surface) -> {
            if (surface) {
                counts[0]++;
                if (y == 23) {
                    counts[1]++;
                }
            }
        });
        assertTrue(counts[1] > counts[0] * 0.2, counts[1] + " of " + counts[0]);
    }

    @Test
    void dunesAreSteeperDownwind() {
        LandformModel dunes = DUNES.make(200, 5, "10", "direction=90");
        int steepEast = 0;
        int steepWest = 0;
        for (int x = -60; x < 60; x++) {
            for (int z = -60; z < 60; z++) {
                int difference = top(dunes, x + 2, z) - top(dunes, x, z);
                steepEast += difference <= -2 ? 1 : 0;
                steepWest += difference >= 2 ? 1 : 0;
            }
        }
        assertTrue(steepEast > steepWest * 2, steepEast + " east, " + steepWest + " west");
    }

    private static int top(LandformModel model, int x, int z) {
        int y = 0;
        while (model.contains(x, y, z)) {
            y++;
        }
        return y;
    }

    @Test
    void widthIsLimited() {
        assertThrows(IllegalArgumentException.class, () -> MOUNTAIN.make(4, 1));
        assertThrows(IllegalArgumentException.class, () -> DUNES.make(LandformGenerator.MAX_WIDTH + 1, 1));
    }
}
