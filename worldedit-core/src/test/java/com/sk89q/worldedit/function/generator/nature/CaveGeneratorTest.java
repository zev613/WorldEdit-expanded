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

import com.sk89q.worldedit.function.generator.shape.ShapeParameters;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CaveGeneratorTest {

    private static NatureModel caves(int x, int y, int z, long seed, String... settings) {
        return CaveGenerator.generate(x, y, z, ShapeParameters.parse(CaveGenerator.PARAMETERS, List.of(settings)), seed,
            (ignored, ignored2, ignored3) -> true);
    }

    @Test
    void cavesAreConnectedAndStayInside() {
        int[][] sizes = {{3, 3, 3}, {5, 40, 5}, {60, 30, 60}, {100, 8, 20}};
        for (int[] size : sizes) {
            for (long seed = 1; seed <= 5; seed++) {
                NatureModel model = caves(size[0], size[1], size[2], seed, "spikes=0", "caverns=1");
                String what = String.join("x", size[0] + "", size[1] + "", size[2] + "") + " seed " + seed;
                assertTrue(model.count() > 0, what);
                assertEquals(1, model.pieces(), what);
                model.forEach((x, y, z, ignored) -> assertTrue(x > 0 && y > 0 && z > 0
                    && x < size[0] - 1 && y < size[1] - 1 && z < size[2] - 1, what + " at " + x + "," + y + "," + z));
            }
        }
    }

    @Test
    void reasonableShareIsCarved() {
        for (long seed = 1; seed <= 5; seed++) {
            double share = caves(80, 50, 80, seed).count() / (80.0 * 50 * 80);
            assertTrue(share > 0.02 && share < 0.4, "seed " + seed + ": " + share);
        }
    }

    @Test
    void spikesNeedRockAndLeaveRoom() {
        int smooth = caves(50, 40, 50, 3, "spikes=0").count();
        assertTrue(caves(50, 40, 50, 3, "spikes=1").count() < smooth);
        assertEquals(smooth, CaveGenerator.generate(50, 40, 50,
            ShapeParameters.parse(CaveGenerator.PARAMETERS, List.of("spikes=1")), 3, (ignored, ignored2, ignored3) -> false).count());
    }

    @Test
    void sameSeedSameCaves() {
        NatureModel first = caves(40, 30, 40, 9);
        NatureModel second = caves(40, 30, 40, 9);
        assertEquals(first.count(), second.count());
        first.forEach((x, y, z, part) -> assertEquals(part, second.get(x, y, z)));
    }

    @Test
    void sizesAreChecked() {
        assertThrows(IllegalArgumentException.class, () -> caves(2, 20, 20, 1));
        assertThrows(IllegalArgumentException.class, () -> caves(1000, 300, 1000, 1));
        assertThrows(IllegalArgumentException.class, () -> caves(5000, 5000, 5000, 1));
    }
}
