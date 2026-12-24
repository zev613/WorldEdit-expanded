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

package com.sk89q.worldedit.function.pattern;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.noise.PerlinNoise;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class NoisePatternTest {

    private static NoisePattern noise(int count, double scale, int seed) {
        List<Pattern> patterns = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            patterns.add(mock(Pattern.class));
        }
        PerlinNoise generator = new PerlinNoise();
        generator.setFrequency(1);
        generator.setOctaveCount(2);
        generator.setSeed(seed);
        return new NoisePattern(patterns, generator, scale);
    }

    @Test
    void everyPatternGetsASimilarShare() {
        NoisePattern pattern = noise(3, 8, 0);
        int[] counts = new int[3];
        for (int x = 0; x < 200; x++) {
            for (int z = 0; z < 200; z++) {
                counts[pattern.indexAt(BlockVector3.at(x, 64, z))]++;
            }
        }
        for (int count : counts) {
            assertEquals(1 / 3.0, count / 40000.0, 0.1);
        }
    }

    @Test
    void neighbouringBlocksUsuallyMatch() {
        NoisePattern pattern = noise(2, 12, 0);
        int same = 0;
        int total = 0;
        for (int x = 0; x < 150; x++) {
            for (int z = 0; z < 150; z++) {
                total++;
                if (pattern.indexAt(BlockVector3.at(x, 64, z)) == pattern.indexAt(BlockVector3.at(x + 1, 64, z))) {
                    same++;
                }
            }
        }
        // Per-block random mixing would give about 50%.
        assertTrue((double) same / total > 0.85, "only " + same + " of " + total + " neighbours match");
    }

    @Test
    void seedChangesTheLayout() {
        NoisePattern first = noise(2, 8, 1);
        NoisePattern second = noise(2, 8, 2);
        int different = 0;
        for (int x = 0; x < 100; x++) {
            for (int z = 0; z < 100; z++) {
                BlockVector3 position = BlockVector3.at(x, 64, z);
                assertEquals(first.indexAt(position), first.indexAt(position));
                if (first.indexAt(position) != second.indexAt(position)) {
                    different++;
                }
            }
        }
        assertTrue(different > 1000, "only " + different + " blocks differ");
    }
}
