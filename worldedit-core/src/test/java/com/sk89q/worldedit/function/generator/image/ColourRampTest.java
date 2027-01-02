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

package com.sk89q.worldedit.function.generator.image;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColourRampTest {

    private static List<String> ramp(String from, String to, String palette) {
        return ColourRamp.blocks(from, to, palette, ignored -> true);
    }

    @Test
    void staysInThePaletteOfBothBlocks() {
        List<String> blocks = ramp("white_wool", "minecraft:black_wool", null);
        assertEquals("white_wool", blocks.getFirst());
        assertEquals("black_wool", blocks.getLast());
        assertTrue(blocks.stream().allMatch(b -> b.endsWith("_wool")), blocks.toString());
        assertTrue(blocks.contains("light_gray_wool") && blocks.contains("gray_wool"), blocks.toString());
    }

    @Test
    void mixesPalettesWhenTheBlocksDiffer() {
        List<String> blocks = ramp("snow_block", "deepslate", null);
        assertEquals("snow_block", blocks.getFirst());
        assertEquals("deepslate", blocks.getLast());
        assertTrue(new HashSet<>(blocks).size() > 4, blocks.toString());
    }

    @Test
    void takesColoursAndAPalette() {
        List<String> blocks = ramp("#ff8000", "#400080", "concrete");
        assertTrue(blocks.stream().allMatch(b -> b.endsWith("_concrete")), blocks.toString());
        assertEquals("orange_concrete", blocks.getFirst());
        assertEquals("purple_concrete", blocks.getLast());
    }

    @Test
    void refusesUnknownBlocksAndPalettes() {
        assertThrows(IllegalArgumentException.class, () -> ramp("nonsense", "stone", null));
        assertThrows(IllegalArgumentException.class, () -> ramp("#ff80", "stone", null));
        assertThrows(IllegalArgumentException.class, () -> ramp("stone", "deepslate", "nonsense"));
        assertThrows(IllegalArgumentException.class, () -> ColourRamp.blocks("stone", "dirt", null, id -> !id.equals("dirt")));
    }
}
