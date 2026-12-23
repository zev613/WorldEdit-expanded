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

import com.google.common.collect.ImmutableList;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.BaseBlock;

import java.util.List;
import java.util.function.ToIntFunction;

import static com.google.common.base.Preconditions.checkArgument;
import static com.google.common.base.Preconditions.checkNotNull;

/**
 * Blends from one pattern to the next along an axis, dithering the blocks in between.
 */
public class GradientPattern extends AbstractPattern {

    private final List<Pattern> patterns;
    private final ToIntFunction<BlockVector3> coordinate;
    private final int min;
    private final int max;

    /**
     * Create a new gradient.
     *
     * @param patterns the patterns to blend between, in order from {@code min} to {@code max}
     * @param coordinate gets the coordinate of a position along the gradient's axis
     * @param min the coordinate at which the gradient starts
     * @param max the coordinate at which the gradient ends
     */
    public GradientPattern(List<Pattern> patterns, ToIntFunction<BlockVector3> coordinate, int min, int max) {
        checkNotNull(coordinate);
        checkArgument(!patterns.isEmpty(), "At least one pattern is required");
        checkArgument(min <= max, "min must be <= max");
        this.patterns = ImmutableList.copyOf(patterns);
        this.coordinate = coordinate;
        this.min = min;
        this.max = max;
    }

    @Override
    public BaseBlock applyBlock(BlockVector3 position) {
        return patterns.get(indexAt(position)).applyBlock(position);
    }

    /**
     * Get the index of the pattern used at a position.
     *
     * @param position the position
     * @return an index into the list of patterns
     */
    public int indexAt(BlockVector3 position) {
        int last = patterns.size() - 1;
        if (last == 0 || max == min) {
            return 0;
        }
        double fraction = (double) (coordinate.applyAsInt(position) - min) / (max - min);
        double scaled = Math.max(0, Math.min(1, fraction)) * last;
        int index = (int) Math.floor(scaled);
        if (index < last && PositionHash.unit(position) < scaled - index) {
            index++;
        }
        return index;
    }
}
