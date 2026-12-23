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
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class GradientPatternTest {

    private static GradientPattern gradient(int count, int min, int max) {
        List<Pattern> patterns = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            patterns.add(mock(Pattern.class));
        }
        return new GradientPattern(patterns, BlockVector3::y, min, max);
    }

    /** The share of blocks in a 32x32 layer at height y that use the pattern at the given index. */
    private static double share(GradientPattern gradient, int y, int index) {
        int hits = 0;
        for (int x = 0; x < 32; x++) {
            for (int z = 0; z < 32; z++) {
                if (gradient.indexAt(BlockVector3.at(x, y, z)) == index) {
                    hits++;
                }
            }
        }
        return hits / 1024.0;
    }

    @Test
    void endsArePure() {
        GradientPattern gradient = gradient(2, 0, 20);
        assertEquals(1, share(gradient, 0, 0));
        assertEquals(1, share(gradient, 20, 1));
        assertEquals(1, share(gradient, -5, 0));
        assertEquals(1, share(gradient, 30, 1));
    }

    @Test
    void middleIsDitheredInProportion() {
        GradientPattern gradient = gradient(2, 0, 20);
        assertEquals(0.25, share(gradient, 5, 1), 0.06);
        assertEquals(0.5, share(gradient, 10, 1), 0.06);
        assertEquals(0.75, share(gradient, 15, 1), 0.06);
    }

    @Test
    void threePatternsPassThroughTheMiddleOne() {
        GradientPattern gradient = gradient(3, 0, 20);
        assertEquals(1, share(gradient, 10, 1));
        assertEquals(0.5, share(gradient, 5, 0), 0.06);
        assertEquals(0.5, share(gradient, 5, 1), 0.06);
        assertEquals(0, share(gradient, 5, 2));
        assertEquals(0.5, share(gradient, 15, 2), 0.06);
    }

    @Test
    void sameBlockAlwaysGetsTheSamePattern() {
        GradientPattern gradient = gradient(2, 0, 20);
        BlockVector3 position = BlockVector3.at(7, 10, -3);
        int first = gradient.indexAt(position);
        for (int i = 0; i < 10; i++) {
            assertEquals(first, gradient.indexAt(position));
        }
    }

    @Test
    void oneBlockTallSelectionUsesTheFirstPattern() {
        assertTrue(share(gradient(2, 5, 5), 5, 0) == 1);
    }
}
