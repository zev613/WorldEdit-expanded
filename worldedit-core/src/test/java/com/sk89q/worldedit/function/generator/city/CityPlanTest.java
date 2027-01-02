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

package com.sk89q.worldedit.function.generator.city;

import com.sk89q.worldedit.function.generator.shape.ShapeParameters;
import com.sk89q.worldedit.function.generator.skyscraper.Skyscraper;
import com.sk89q.worldedit.function.generator.style.StyleRole;
import com.sk89q.worldedit.math.BlockVector3;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CityPlanTest {

    private static final List<String> STYLES = List.of("modern", "art_deco", "futuristic", "gothic", "brutalist",
        "glass", "brick", "sandstone");

    @FunctionalInterface
    private interface Ground {
        int height(int x, int z);
    }

    private static CityPlan plan(int width, int length, long seed, Ground ground, String... settings) {
        boolean[][] inside = new boolean[width][length];
        int[][] heights = new int[width][length];
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < length; z++) {
                inside[x][z] = true;
                heights[x][z] = ground.height(x, z);
            }
        }
        return new CityPlan(inside, heights, 319, ShapeParameters.parse(CityPlan.PARAMETERS, List.of(settings)), STYLES,
            seed);
    }

    private static int hills(int x, int z) {
        return 70 + (int) Math.round(12 * Math.sin(x / 23.0) + 9 * Math.cos(z / 17.0));
    }

    private static boolean isStreet(CityPlan plan, int x, int z) {
        return plan.surface(x, z) == CityPlan.Surface.ROAD || plan.surface(x, z) == CityPlan.Surface.LINE;
    }

    /**
     * Every building stands in the city, off the roads, apart from the others, with a way in and stairs.
     */
    private static void check(CityPlan plan, String what) {
        Set<BlockVector3> taken = new HashSet<>();
        for (CityPlan.Building building : plan.buildings()) {
            Skyscraper tower = building.skyscraper();
            String where = what + ": " + tower.width() + "x" + tower.depth() + ", " + tower.stories() + " stories, shape "
                + tower.shape() + ", setbacks " + tower.setbacks() + " at " + building.position(0, 0, 0);
            assertTrue(tower.hasCore() || tower.stories() == 1, where + " has no stairs");
            for (int x = 0; x < tower.width(); x++) {
                for (int z = 0; z < tower.depth(); z++) {
                    BlockVector3 position = building.position(x, 0, z);
                    assertNotNull(plan.surface(position.x(), position.z()), where);
                    assertTrue(!isStreet(plan, position.x(), position.z()), where + " is on the road");
                    assertTrue(taken.add(position.withY(0)), where + " is inside another building");
                }
            }
            // the door opens onto the sidewalk, on the same level
            BlockVector3 outside = building.position((tower.width() - 1) / 2, 0, -2);
            assertEquals(CityPlan.Surface.SIDEWALK, plan.surface(outside.x(), outside.z()), where);
            assertEquals(building.y(), plan.level(outside.x(), outside.z()), where);
            int[] top = new int[1];
            tower.generate(new Skyscraper.Sink() {
                @Override
                public void block(int x, int y, int z, StyleRole role) {
                    top[0] = Math.max(top[0], y);
                }

                @Override
                public void air(int x, int y, int z) {
                }
            });
            assertTrue(building.y() + top[0] <= 319, where + " is higher than the world");
        }
        for (CityPlan.Spot lamp : plan.lamps()) {
            assertEquals(CityPlan.Surface.SIDEWALK, plan.surface(lamp.x(), lamp.z()), what);
        }
        for (CityPlan.Spot tree : plan.trees()) {
            assertEquals(CityPlan.Surface.GRASS, plan.surface(tree.x(), tree.z()), what);
            assertTrue(!taken.contains(BlockVector3.at(tree.x(), 0, tree.z())), what + ": tree in a building");
        }
    }

    @Test
    void buildingsFitInAllKindsOfCities() {
        int[][] sizes = {{40, 40}, {60, 45}, {100, 100}, {137, 83}, {200, 150}, {64, 240}};
        for (int[] size : sizes) {
            for (int seed = 1; seed <= 12; seed++) {
                check(plan(size[0], size[1], seed, (_, _) -> 64), size[0] + "x" + size[1] + " flat seed " + seed);
                check(plan(size[0], size[1], seed, CityPlanTest::hills, "height=40"),
                    size[0] + "x" + size[1] + " hills seed " + seed);
            }
        }
        for (String block : List.of("block=16", "block=24", "block=60", "block=120")) {
            for (String street : List.of("street=3", "street=8", "street=15", "sidewalk=5")) {
                check(plan(190, 170, 3, (_, _) -> 64, block, street), block + " " + street);
            }
        }
        check(plan(100, 100, 3, (_, _) -> 250, "height=100"), "near the top of the world");
    }

    @Test
    void streetsClimbOneBlockAtATime() {
        CityPlan plan = plan(200, 200, 4, CityPlanTest::hills);
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int x = 0; x < 199; x++) {
            for (int z = 0; z < 199; z++) {
                lowest = Math.min(lowest, plan.level(x, z));
                highest = Math.max(highest, plan.level(x, z));
                if (isStreet(plan, x, z) && isStreet(plan, x + 1, z)) {
                    assertTrue(Math.abs(plan.level(x, z) - plan.level(x + 1, z)) <= 1);
                }
                if (isStreet(plan, x, z) && isStreet(plan, x, z + 1)) {
                    assertTrue(Math.abs(plan.level(x, z) - plan.level(x, z + 1)) <= 1);
                }
            }
        }
        assertTrue(highest - lowest > 10, "the city follows the hills: " + lowest + " to " + highest);
    }

    @Test
    void tallestInTheMiddle() {
        CityPlan plan = plan(260, 260, 9, (_, _) -> 64, "height=30");
        double middle = 0;
        int middleCount = 0;
        double edge = 0;
        int edgeCount = 0;
        for (CityPlan.Building building : plan.buildings()) {
            double distance = Math.hypot(building.x() - 130, building.z() - 130);
            if (distance < 60) {
                middle += building.skyscraper().stories();
                middleCount++;
            } else if (distance > 110) {
                edge += building.skyscraper().stories();
                edgeCount++;
            }
        }
        assertTrue(middle / middleCount > 2 * edge / edgeCount);
        assertEquals(30, plan.buildings().stream().mapToInt(b -> b.skyscraper().stories()).max().orElse(0));
    }

    @Test
    void oddShapesAreRespected() {
        boolean[][] inside = new boolean[160][160];
        int[][] heights = new int[160][160];
        for (int x = 0; x < 160; x++) {
            for (int z = 0; z < 160; z++) {
                inside[x][z] = Math.hypot(x - 80, z - 80) < 78;
                heights[x][z] = inside[x][z] ? 64 : CityPlan.NO_GROUND;
            }
        }
        CityPlan plan = new CityPlan(inside, heights, 319, ShapeParameters.parse(CityPlan.PARAMETERS, List.of()),
            STYLES, 5);
        check(plan, "circle");
        assertNull(plan.surface(0, 0));
        assertTrue(plan.buildings().size() > 5);
    }

    @Test
    void sameSeedSameCity() {
        CityPlan first = plan(120, 120, 7, (_, _) -> 64);
        CityPlan second = plan(120, 120, 7, (_, _) -> 64);
        assertEquals(first.trees(), second.trees());
        assertEquals(heights(first), heights(second));
        assertNotEquals(heights(first), heights(plan(120, 120, 8, (_, _) -> 64)));
    }

    private static List<String> heights(CityPlan plan) {
        return plan.buildings().stream().map(b -> b.x() + "," + b.z() + "," + b.skyscraper().stories()).toList();
    }

    @Test
    void impossibleCitiesAreExplained() {
        assertThrows(IllegalArgumentException.class, () -> plan(30, 100, 1, (_, _) -> 64));
        assertThrows(IllegalArgumentException.class, () -> plan(100, 100, 1, (_, _) -> CityPlan.NO_GROUND));
        assertEquals(0, plan(100, 100, 1, (_, _) -> 64, "density=0", "height=5").buildings().size());
    }
}
