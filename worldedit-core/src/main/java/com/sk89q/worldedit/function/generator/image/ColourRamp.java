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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import javax.annotation.Nullable;

/**
 * Picks blocks whose colours run smoothly from one colour to another.
 */
public final class ColourRamp {

    private static final int STEPS = 24;

    /**
     * One end of the ramp: a colour, and the block it was given as, or null if it was given as a colour.
     */
    private static final class End {
        private final double[] lab;
        private final @Nullable BlockPalette.Entry block;

        private End(double[] lab, @Nullable BlockPalette.Entry block) {
            this.lab = lab;
            this.block = block;
        }

        double[] lab() {
            return lab;
        }

        @Nullable BlockPalette.Entry block() {
            return block;
        }
    }

    private ColourRamp() {
    }

    /**
     * Pick blocks for a ramp.
     *
     * @param from the first block (e.g. {@code white_wool}) or colour ({@code #ff8000})
     * @param to the last block or colour
     * @param palette the palettes to choose from, or null to choose from the palette both blocks are in,
     *     or from every block if they are in different ones
     * @param exists which block ids exist
     * @return block ids, evenly spaced along the ramp; a block is repeated where it is the best match for longer
     * @throws IllegalArgumentException if a block, colour or palette is unknown
     */
    public static List<String> blocks(String from, String to, @Nullable String palette, Predicate<String> exists) {
        End first = end(from, exists);
        End last = end(to, exists);
        String names = palette;
        if (names == null) {
            names = first.block() != null && last.block() != null && first.block().group().equals(last.block().group())
                ? first.block().group() : "all";
        }
        ColorMatcher matcher = new ColorMatcher(BlockPalette.forName(names, exists));
        List<String> blocks = new ArrayList<>();
        for (int i = 0; i <= STEPS; i++) {
            double t = (double) i / STEPS;
            double[] lab = new double[3];
            for (int j = 0; j < 3; j++) {
                lab[j] = first.lab()[j] * (1 - t) + last.lab()[j] * t;
            }
            blocks.add(matcher.nearest(lab).id());
        }
        // start and end with the very blocks asked for, whatever the palette
        if (first.block() != null) {
            blocks.set(0, first.block().id());
        }
        if (last.block() != null) {
            blocks.set(STEPS, last.block().id());
        }
        return blocks;
    }

    private static End end(String text, Predicate<String> exists) {
        String name = text.trim().toLowerCase(Locale.ROOT);
        if (name.matches("#[0-9a-f]{6}")) {
            return new End(ColorMatcher.toLab(Integer.parseInt(name.substring(1), 16)), null);
        }
        String id = name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name;
        for (BlockPalette.Entry entry : BlockPalette.all()) {
            if (entry.id().equals(id) && exists.test(id)) {
                return new End(ColorMatcher.toLab(entry.rgb()), entry);
            }
        }
        throw new IllegalArgumentException("'" + text.trim() + "' can't be the end of a colour gradient. Use a plain "
            + "full block such as white_wool, stone or oak_planks, or a colour such as #ff8000. "
            + "To choose the blocks yourself, list them: #gradient[y][stone,andesite].");
    }
}
